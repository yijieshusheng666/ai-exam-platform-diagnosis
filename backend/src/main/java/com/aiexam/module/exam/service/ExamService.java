package com.aiexam.module.exam.service;

import com.aiexam.module.grading.mapper.GradingMapper;
import com.aiexam.module.grading.entity.Grading;
import com.aiexam.module.exam.mapper.MakeupRequestMapper;
import com.aiexam.module.exam.entity.MakeupRequest;
import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.FlowStatus;
import com.aiexam.module.exam.dto.CreateExamRequest;
import com.aiexam.module.exam.dto.ExamVO;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.entity.ExamClass;
import com.aiexam.module.exam.entity.ExamSession;
import com.aiexam.module.exam.entity.ExamSnapshotAnswer;
import com.aiexam.module.exam.entity.ExamSnapshotQuestion;
import com.aiexam.module.exam.mapper.ExamClassMapper;
import com.aiexam.module.exam.mapper.ExamMapper;
import com.aiexam.module.exam.mapper.ExamSessionMapper;
import com.aiexam.module.exam.mapper.ExamSnapshotAnswerMapper;
import com.aiexam.module.exam.mapper.ExamSnapshotQuestionMapper;
import com.aiexam.module.org.entity.ClassInfo;
import com.aiexam.module.org.mapper.ClassInfoMapper;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.org.service.StatusLogService;
import com.aiexam.module.paper.dto.PaperVO;
import com.aiexam.module.paper.entity.Paper;
import com.aiexam.module.paper.entity.PaperQuestion;
import com.aiexam.module.paper.service.PaperService;
import com.aiexam.module.question.entity.Question;
import com.aiexam.module.question.entity.QuestionKp;
import com.aiexam.module.question.mapper.QuestionKpMapper;
import com.aiexam.module.question.mapper.QuestionMapper;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 考试模块服务（FR-03-01 考试计划）。
 * 考试模块在发布时对试卷做快照，此后题库的修改不影响已发布考试（AC-15）。
 */
@Service
public class ExamService {

    private final MakeupRequestMapper makeupMapper;
    private final GradingMapper gradingMapper;
    private final ExamMapper examMapper;
    private final ExamClassMapper examClassMapper;
    private final ExamSessionMapper examSessionMapper;
    private final ExamSnapshotQuestionMapper snapshotQuestionMapper;
    private final ExamSnapshotAnswerMapper snapshotAnswerMapper;
    private final QuestionMapper questionMapper;
    private final QuestionKpMapper questionKpMapper;
    private final ClassInfoMapper classInfoMapper;
    private final PaperService paperService;
    private final DataScopeService dataScopeService;
    private final AuditService auditService;
    private final StatusLogService statusLogService;

    public ExamService(GradingMapper gradingMapper,
                       MakeupRequestMapper makeupMapper, ExamMapper examMapper,
                       ExamClassMapper examClassMapper,
                       ExamSessionMapper examSessionMapper,
                       ExamSnapshotQuestionMapper snapshotQuestionMapper,
                       ExamSnapshotAnswerMapper snapshotAnswerMapper,
                       QuestionMapper questionMapper,
                       QuestionKpMapper questionKpMapper,
                       ClassInfoMapper classInfoMapper,
                       PaperService paperService,
                       DataScopeService dataScopeService,
                       AuditService auditService,
                       StatusLogService statusLogService) {
        this.makeupMapper = makeupMapper;
        this.gradingMapper = gradingMapper;
        this.examMapper = examMapper;
        this.examClassMapper = examClassMapper;
        this.examSessionMapper = examSessionMapper;
        this.snapshotQuestionMapper = snapshotQuestionMapper;
        this.snapshotAnswerMapper = snapshotAnswerMapper;
        this.questionMapper = questionMapper;
        this.questionKpMapper = questionKpMapper;
        this.classInfoMapper = classInfoMapper;
        this.paperService = paperService;
        this.dataScopeService = dataScopeService;
        this.auditService = auditService;
        this.statusLogService = statusLogService;
    }

    // ------------------------------------------------------------------
    // 创建考试计划
    // ------------------------------------------------------------------

    /** 表 6-2：POST /api/exams 创建考试计划。 */
    @Transactional
    public ExamVO create(CreateExamRequest req) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader() && !user.isAcademicAdmin()) {
            throw BizException.forbidden("仅教师、教研组长与教务管理员可创建考试计划");
        }
        if (!req.getEndAt().isAfter(req.getStartAt())) {
            throw new BizException("结束时间必须晚于开始时间");
        }
        if (req.getDuration() == null || req.getDuration() <= 0) {
            throw new BizException("作答时长必须为正整数分钟");
        }
        if (req.getClassIds() == null || req.getClassIds().isEmpty()) {
            throw new BizException("至少选择一个参考班级");
        }

        Paper paper = paperService.requirePaper(req.getPaperId());

        // 发布前需通过完整性检查，检查不通过不允许发布
        PaperVO.IntegrityCheck check = paperService.integrityCheck(paper.getId());
        if (!check.isPassed()) {
            throw new BizException("试卷完整性检查未通过，不允许发布：" + String.join("；", check.getProblems()));
        }

        Exam exam = new Exam();
        exam.setPaperId(paper.getId());
        exam.setTitle(req.getTitle());
        exam.setStartAt(req.getStartAt());
        exam.setEndAt(req.getEndAt());
        exam.setDuration(req.getDuration());
        exam.setAllowEarlySubmit(req.getAllowEarlySubmit() == null || req.getAllowEarlySubmit());
        exam.setProctorEnabled(req.getProctorEnabled() != null && req.getProctorEnabled());
        exam.setStatus(FlowStatus.PUBLISHED.name());
        exam.setScorePublished(false);
        exam.setCreatorId(user.getId());
        exam.setCreatedAt(LocalDateTime.now());
        examMapper.insert(exam);

        for (Long classId : req.getClassIds().stream().distinct().toList()) {
            dataScopeService.assertClassReadable(user, classId);
            ClassInfo ci = classInfoMapper.selectById(classId);
            if (ci == null) {
                throw new BizException("班级不存在: " + classId);
            }
            ExamClass ec = new ExamClass();
            ec.setExamId(exam.getId());
            ec.setClassId(classId);
            examClassMapper.insert(ec);
        }

        // 对试卷做快照
        createSnapshot(exam.getId(), paper.getId());

        // 累加题目使用次数
        paperService.increaseUsageForPaper(paper.getId());

        statusLogService.log("EXAM", exam.getId(), null, FlowStatus.PUBLISHED.name(), "考试计划发布");
        auditService.record("EXAM_CREATE", "EXAM", exam.getId(),
                Map.of("paperId", paper.getId(), "classCount", req.getClassIds().size()));
        return getVo(exam.getId());
    }

    /** 试卷快照：题目内容与标准答案分离存储。 */
    @Transactional
    public void createSnapshot(Long examId, Long paperId) {
        List<PaperQuestion> pqs = paperService.paperQuestions(paperId);
        List<Long> qIds = pqs.stream().map(PaperQuestion::getQuestionId).toList();
        if (qIds.isEmpty()) {
            throw new BizException("试卷中没有题目，无法生成快照");
        }
        Map<Long, Question> qMap = questionMapper.selectBatchIds(qIds).stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, List<QuestionKp>> kpRelMap = questionKpMapper.selectList(
                        new LambdaQueryWrapper<QuestionKp>().in(QuestionKp::getQuestionId, qIds))
                .stream().collect(Collectors.groupingBy(QuestionKp::getQuestionId));

        for (PaperQuestion pq : pqs) {
            Question q = qMap.get(pq.getQuestionId());
            if (q == null) {
                throw new BizException("题目不存在: " + pq.getQuestionId());
            }
            ExamSnapshotQuestion sq = new ExamSnapshotQuestion();
            sq.setExamId(examId);
            sq.setQuestionId(q.getId());
            sq.setSeq(pq.getSeq());
            sq.setScore(pq.getScore());
            sq.setType(q.getType());
            sq.setStem(q.getStem());
            sq.setOptions(q.getOptions());
            sq.setDifficulty(q.getDifficulty());
            // 知识点关联一并快照，保证诊断结果不受后续题库修改影响
            List<Map<String, Object>> rels = new ArrayList<>();
            for (QuestionKp rel : kpRelMap.getOrDefault(q.getId(), Collections.emptyList())) {
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("kpId", rel.getKpId());
                m.put("isPrimary", Boolean.TRUE.equals(rel.getIsPrimary()));
                m.put("weight", rel.getWeight() == null ? 1.0 : rel.getWeight().doubleValue());
                rels.add(m);
            }
            sq.setKpRelations(JsonUtils.toJson(rels));
            snapshotQuestionMapper.insert(sq);

            ExamSnapshotAnswer sa = new ExamSnapshotAnswer();
            sa.setExamId(examId);
            sa.setQuestionId(q.getId());
            sa.setAnswer(q.getAnswer());
            sa.setScoringPoints(q.getScoringPoints());
            sa.setAnalysis(q.getAnalysis());
            sa.setGradingRuleOverride(q.getGradingRuleOverride());
            snapshotAnswerMapper.insert(sa);
        }
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public Exam requireExam(Long id) {
        Exam exam = examMapper.selectById(id);
        if (exam == null) {
            throw BizException.notFound("考试不存在");
        }
        return exam;
    }

    public Exam lockExam(Long id) {
        Exam exam = examMapper.selectOne(new LambdaQueryWrapper<Exam>().eq(Exam::getId, id).last("FOR UPDATE"));
        if (exam == null) throw BizException.notFound("考试不存在");
        return exam;
    }

    public Exam requireReadable(Long id) {
        Exam exam = requireExam(id);
        CurrentUser user = UserContext.require();
        if (user.isStudent()) {
            assertStudentInExamClasses(id, user.getClassId());
        } else if (user.isTeacher()) {
            Set<Long> ids = dataScopeService.readableClassIds(user);
            if (examClassIds(id).stream().noneMatch(ids::contains)) {
                auditService.recordDenied("EXAM_SCOPE", "EXAM", id, Map.of("actor", user.getId()), null);
                throw BizException.forbidden("无权访问该考试");
            }
        }
        return exam;
    }

    public void assertManageAll(Long id) {
        CurrentUser user = UserContext.require();
        if (user.isTeacher()) {
            List<Long> ids = examClassIds(id);
            if (ids.isEmpty()) throw BizException.forbidden("考试未关联班级");
            for (Long cid : ids) dataScopeService.assertClassReadable(user, cid);
        }
    }

    public ExamSnapshotQuestion snapshotQuestion(Long examId, Long questionId) {
        ExamSnapshotQuestion q = snapshotQuestionMapper.selectOne(new LambdaQueryWrapper<ExamSnapshotQuestion>()
                .eq(ExamSnapshotQuestion::getExamId, examId)
                .eq(ExamSnapshotQuestion::getQuestionId, questionId));
        if (q == null) throw BizException.notFound("该题不属于本次考试");
        return q;
    }

    public ExamVO getVo(Long id) {
        Exam exam = requireExam(id);
        ExamVO vo = new ExamVO();
        vo.setId(exam.getId());
        vo.setPaperId(exam.getPaperId());
        Paper paper = paperService.requirePaper(exam.getPaperId());
        vo.setPaperTitle(paper.getTitle());
        vo.setTitle(exam.getTitle());
        vo.setStartAt(exam.getStartAt());
        vo.setEndAt(exam.getEndAt());
        vo.setDuration(exam.getDuration());
        vo.setAllowEarlySubmit(exam.getAllowEarlySubmit());
        vo.setProctorEnabled(exam.getProctorEnabled());
        vo.setStatus(exam.getStatus());
        vo.setScorePublished(exam.getScorePublished());
        vo.setCreatorId(exam.getCreatorId());
        vo.setCreatedAt(exam.getCreatedAt());


        List<ExamClass> ecs = examClassMapper.selectList(new LambdaQueryWrapper<ExamClass>()
                .eq(ExamClass::getExamId, id));
        vo.setClassIds(ecs.stream().map(ExamClass::getClassId).toList());
        if (!ecs.isEmpty()) {
            Set<Long> classIds = ecs.stream().map(ExamClass::getClassId).collect(Collectors.toSet());
            vo.setClassNames(classInfoMapper.selectBatchIds(classIds).stream()
                    .map(ClassInfo::getName).toList());
        }

        List<ExamSnapshotQuestion> snapshot = snapshotQuestionMapper.selectList(
                new LambdaQueryWrapper<ExamSnapshotQuestion>().select(ExamSnapshotQuestion::getScore)
                        .eq(ExamSnapshotQuestion::getExamId, id));
        vo.setTotalScore(snapshot.stream().mapToInt(ExamSnapshotQuestion::getScore).sum());
        vo.setQuestionCount(snapshot.size());

        CurrentUser user = UserContext.get();
        if (user != null && user.isStudent()) {
            ExamSession session = examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                    .eq(ExamSession::getExamId, id)
                    .eq(ExamSession::getStudentId, user.getId())
                    .last("LIMIT 1"));
            if (session != null) {
                vo.setSessionId(session.getId());
                vo.setSubmitType(session.getSubmitType());
                if (Boolean.TRUE.equals(exam.getScorePublished())) vo.setMyScore(session.getTotalScore());
                vo.setSessionStatus(session.getStatus());
                vo.setSessionStartedAt(session.getStartedAt());
                vo.setSessionDeadlineAt(session.getDeadlineAt());
            }
        }
        return vo;
    }

    /** 考试列表：学生看本人参考的考试，教师及以上看数据范围内的考试。 */
    public List<ExamVO> list(Long classId, String status) {
        CurrentUser user = UserContext.require();
        List<Exam> exams;
        if (user.isStudent()) {
            if (user.getClassId() == null) {
                return Collections.emptyList();
            }
            List<Long> examIds = examClassMapper.selectList(new LambdaQueryWrapper<ExamClass>()
                            .eq(ExamClass::getClassId, user.getClassId()))
                    .stream().map(ExamClass::getExamId).distinct().toList();
            if (examIds.isEmpty()) {
                return Collections.emptyList();
            }
            LambdaQueryWrapper<Exam> qw = new LambdaQueryWrapper<Exam>().in(Exam::getId, examIds);
            if (status != null && !status.isBlank()) {
                qw.eq(Exam::getStatus, status);
            }
            qw.orderByDesc(Exam::getStartAt);
            exams = examMapper.selectList(qw);
        } else {
            Set<Long> readable = dataScopeService.readableClassIds(user);
            if (classId != null) {
                if (!readable.contains(classId)) {
                    dataScopeService.assertClassReadable(user, classId);
                }
                List<Long> examIds = examClassMapper.selectList(new LambdaQueryWrapper<ExamClass>()
                                .eq(ExamClass::getClassId, classId))
                        .stream().map(ExamClass::getExamId).distinct().toList();
                if (examIds.isEmpty()) {
                    return Collections.emptyList();
                }
                LambdaQueryWrapper<Exam> qw = new LambdaQueryWrapper<Exam>().in(Exam::getId, examIds);
                if (status != null && !status.isBlank()) {
                    qw.eq(Exam::getStatus, status);
                }
                qw.orderByDesc(Exam::getStartAt);
                exams = examMapper.selectList(qw);
            } else {
                LambdaQueryWrapper<Exam> qw = new LambdaQueryWrapper<>();
                if (status != null && !status.isBlank()) {
                    qw.eq(Exam::getStatus, status);
                }
                qw.orderByDesc(Exam::getStartAt);
                exams = examMapper.selectList(qw);
                if (!user.isAdminSide() && !user.isResearchLeader()) {
                    // 教师：仅可见所授班级涉及的考试
                    List<Long> examIds = examClassMapper.selectList(null).stream()
                            .filter(ec -> readable.contains(ec.getClassId()))
                            .map(ExamClass::getExamId).distinct().toList();
                    Set<Long> idSet = Set.copyOf(examIds);
                    exams = exams.stream().filter(e -> idSet.contains(e.getId())).toList();
                }
            }
        }
        List<ExamVO> out = new ArrayList<>();
        for (Exam e : exams) {
            out.add(getVo(e.getId()));
        }
        return out;
    }

    /** 校验学生是否在参考班级内。 */
    public void assertStudentInExamClasses(Long examId, Long classId) {
        if (classId == null) {
            throw BizException.forbidden("学生未分配班级，无法参加考试");
        }
        long count = examClassMapper.selectCount(new LambdaQueryWrapper<ExamClass>()
                .eq(ExamClass::getExamId, examId)
                .eq(ExamClass::getClassId, classId));
        if (count == 0) {
            throw BizException.forbidden("不在本次考试的参考班级内");
        }
    }

    /** 考试参考班级 id 列表。 */
    public List<Long> examClassIds(Long examId) {
        return examClassMapper.selectList(new LambdaQueryWrapper<ExamClass>()
                        .eq(ExamClass::getExamId, examId))
                .stream().map(ExamClass::getClassId).toList();
    }

    /** 快照题目清单。 */
    public List<ExamSnapshotQuestion> snapshotQuestions(Long examId) {
        return snapshotQuestionMapper.selectList(new LambdaQueryWrapper<ExamSnapshotQuestion>()
                .eq(ExamSnapshotQuestion::getExamId, examId)
                .orderByAsc(ExamSnapshotQuestion::getSeq));
    }

    public Map<Long, ExamSnapshotAnswer> snapshotAnswers(Long examId) {
        return snapshotAnswerMapper.selectList(new LambdaQueryWrapper<ExamSnapshotAnswer>()
                        .eq(ExamSnapshotAnswer::getExamId, examId))
                .stream().collect(Collectors.toMap(ExamSnapshotAnswer::getQuestionId, a -> a));
    }

    /** 更新考试状态并记录跃迁。 */
    @Transactional
    public void updateStatus(Long examId, String toStatus, String remark) {
        Exam exam = requireExam(examId);
        String from = exam.getStatus();
        if (Objects.equals(from, toStatus)) {
            return;
        }
        exam.setStatus(toStatus);
        examMapper.updateById(exam);
        statusLogService.log("EXAM", examId, from, toStatus, remark);
    }

    /** 成绩确认发布（发布前学生不可见）。 */
    @Transactional
    public void publishScores(Long examId) {
        Exam exam = lockExam(examId);
        assertManageAll(examId);
        if (Boolean.TRUE.equals(exam.getScorePublished())) {
            return;
        }
        var sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId));
        if (sessions.isEmpty() || sessions.stream().anyMatch(s -> "IN_PROGRESS".equals(s.getStatus()))) {
            throw BizException.conflict("暂无交卷记录或仍有学生作答中，不能发布成绩");
        }
        long expected = sessions.size() * snapshotQuestionMapper.selectCount(new LambdaQueryWrapper<ExamSnapshotQuestion>()
                .eq(ExamSnapshotQuestion::getExamId, examId));
        long completed = gradingMapper.selectCount(new LambdaQueryWrapper<Grading>()
                .in(Grading::getSessionId, sessions.stream().map(ExamSession::getId).toList())
                .isNotNull(Grading::getFinalScore));
        if (expected == 0 || completed != expected) throw BizException.conflict("仍有题目未评分，不能发布成绩");
        if (makeupMapper.selectCount(new LambdaQueryWrapper<MakeupRequest>()
                .eq(MakeupRequest::getExamId, examId)
                .eq(MakeupRequest::getStatus, "PENDING")) > 0) {
            throw BizException.conflict("请先处理待审核的补交申请");
        }
        exam.setScorePublished(true);
        examMapper.updateById(exam);
        statusLogService.log("EXAM", examId, exam.getStatus(), exam.getStatus(), "成绩确认发布");
        auditService.record("SCORE_PUBLISH", "EXAM", examId, Map.of("published", true));
    }
}
