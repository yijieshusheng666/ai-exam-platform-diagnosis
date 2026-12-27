package com.aiexam.module.diagnosis.service;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.Confidence;
import com.aiexam.common.enums.FlowStatus;
import com.aiexam.common.enums.MasteryLevel;
import com.aiexam.module.diagnosis.engine.MasteryCalculator;
import com.aiexam.module.diagnosis.entity.Diagnosis;
import com.aiexam.module.diagnosis.entity.WrongItem;
import com.aiexam.module.diagnosis.mapper.DiagnosisMapper;
import com.aiexam.module.diagnosis.mapper.WrongItemMapper;
import com.aiexam.module.exam.entity.Answer;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.entity.ExamSession;
import com.aiexam.module.exam.entity.ExamSnapshotAnswer;
import com.aiexam.module.exam.entity.ExamSnapshotQuestion;
import com.aiexam.module.exam.mapper.AnswerMapper;
import com.aiexam.module.exam.mapper.ExamSessionMapper;
import com.aiexam.module.exam.service.ExamService;
import com.aiexam.module.grading.entity.Grading;
import com.aiexam.module.grading.mapper.GradingMapper;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.model.ModelGateway;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 诊断模块服务（FR-05-01 知识点掌握度计算、FR-05-02 薄弱项识别、FR-05-03 学情报告）。
 *
 * 诊断在成绩发布后异步执行。指标计算层不依赖模型，保证诊断结果可复现；
 * 模型只影响归因描述，不影响掌握度数值。
 */
@Service
public class DiagnosisService {

    private static final Logger log = LoggerFactory.getLogger(DiagnosisService.class);

    /** 薄弱项阈值：掌握度低于该值视为薄弱项（薄弱与未掌握）。 */
    private static final double WEAK_THRESHOLD = 60.0;

    private final DiagnosisMapper diagnosisMapper;
    private final WrongItemMapper wrongItemMapper;
    private final ExamSessionMapper examSessionMapper;
    private final AnswerMapper answerMapper;
    private final GradingMapper gradingMapper;
    private final ExamService examService;
    private final KnowledgePointMapper knowledgePointMapper;
    private final SysUserMapper sysUserMapper;
    private final DataScopeService dataScopeService;
    private final AuditService auditService;
    private final ModelGateway modelGateway;

    public DiagnosisService(DiagnosisMapper diagnosisMapper,
                            WrongItemMapper wrongItemMapper,
                            ExamSessionMapper examSessionMapper,
                            AnswerMapper answerMapper,
                            GradingMapper gradingMapper,
                            ExamService examService,
                            KnowledgePointMapper knowledgePointMapper,
                            SysUserMapper sysUserMapper,
                            DataScopeService dataScopeService,
                            AuditService auditService,
                            ModelGateway modelGateway) {
        this.diagnosisMapper = diagnosisMapper;
        this.wrongItemMapper = wrongItemMapper;
        this.examSessionMapper = examSessionMapper;
        this.answerMapper = answerMapper;
        this.gradingMapper = gradingMapper;
        this.examService = examService;
        this.knowledgePointMapper = knowledgePointMapper;
        this.sysUserMapper = sysUserMapper;
        this.dataScopeService = dataScopeService;
        this.auditService = auditService;
        this.modelGateway = modelGateway;
    }

    // ------------------------------------------------------------------
    // 诊断执行
    // ------------------------------------------------------------------

    /** 成绩发布后异步触发整场考试的诊断。 */
    @Async("diagnosisExecutor")
    @Transactional
    public void diagnoseExamAsync(Long examId) {
        diagnoseExam(examId);
    }

    /** 对整场考试执行诊断。同一批数据多次计算得到相同结果（AC-12）。 */
    @Transactional
    public int diagnoseExam(Long examId) {
        Exam exam = examService.lockExam(examId);
        if (UserContext.get() != null) examService.assertManageAll(examId);
        if (!Boolean.TRUE.equals(exam.getScorePublished())) throw BizException.conflict("成绩发布后才能生成诊断");
        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .ne(ExamSession::getStatus, "IN_PROGRESS"));
        int count = 0;
        for (ExamSession session : sessions) {
            diagnoseStudent(examId, session.getStudentId());
            collectWrongItems(examId, session);
            count++;
        }
        if (!FlowStatus.DIAGNOSED.name().equals(exam.getStatus())
                && !FlowStatus.ARCHIVED.name().equals(exam.getStatus())) {
            examService.updateStatus(examId, FlowStatus.DIAGNOSED.name(), "诊断完成");
        }
        auditService.record("DIAGNOSIS_RUN", "EXAM", examId, Map.of("studentCount", count));
        return count;
    }

    /**
     * 计算单个学生在某场考试中各知识点的掌握度。
     * 计算完全确定性：同一批数据重复诊断三次，掌握度与置信度完全一致。
     */
    @Transactional
    public List<Diagnosis> diagnoseStudent(Long examId, Long studentId) {
        ExamSession session = examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .eq(ExamSession::getStudentId, studentId)
                .last("LIMIT 1"));
        if (session == null) {
            return Collections.emptyList();
        }

        List<ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(examId);
        Map<Long, Grading> gradingMap = gradingMapper.selectList(new LambdaQueryWrapper<Grading>()
                        .eq(Grading::getSessionId, session.getId()))
                .stream().collect(Collectors.toMap(Grading::getQuestionId, g -> g));
        Map<Long, Answer> answerMap = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                        .eq(Answer::getSessionId, session.getId()))
                .stream().collect(Collectors.toMap(Answer::getQuestionId, a -> a));

        // 按知识点归集观测
        Map<Long, List<MasteryCalculator.Observation>> byKp = new LinkedHashMap<>();
        for (ExamSnapshotQuestion sq : snapshot) {
            List<Map<String, Object>> rels = JsonUtils.toObj(sq.getKpRelations(), List.class);
            if (rels == null || rels.isEmpty()) {
                continue;
            }
            Grading g = gradingMap.get(sq.getQuestionId());
            Answer a = answerMap.get(sq.getQuestionId());
            boolean answered = a != null && a.getContent() != null && !a.getContent().isBlank()
                    && !"null".equals(a.getContent());
            double finalScore = g == null || g.getFinalScore() == null ? 0 : g.getFinalScore().doubleValue();
            String errorType = resolveErrorType(sq, g, a, answered);

            for (Object relObj : rels) {
                if (!(relObj instanceof Map<?, ?> rel)) {
                    continue;
                }
                Object kpIdObj = rel.get("kpId");
                if (kpIdObj == null) {
                    continue;
                }
                Long kpId = ((Number) kpIdObj).longValue();
                double weight = rel.get("weight") instanceof Number n ? n.doubleValue() : 1.0;

                MasteryCalculator.Observation o = new MasteryCalculator.Observation();
                o.questionId = sq.getQuestionId();
                o.difficulty = sq.getDifficulty() == null ? 3 : sq.getDifficulty();
                o.kpWeight = weight;
                o.fullScore = sq.getScore();
                o.finalScore = finalScore;
                o.answered = answered;
                o.durationSec = a == null || a.getDurationSec() == null ? 0 : a.getDurationSec();
                o.errorType = errorType;
                byKp.computeIfAbsent(kpId, k -> new ArrayList<>()).add(o);
            }
        }

        // 清除旧结果后重算，保证可复现
        diagnosisMapper.delete(new LambdaQueryWrapper<Diagnosis>()
                .eq(Diagnosis::getExamId, examId)
                .eq(Diagnosis::getStudentId, studentId));

        List<Diagnosis> saved = new ArrayList<>();
        for (Map.Entry<Long, List<MasteryCalculator.Observation>> e : byKp.entrySet()) {
            MasteryCalculator.Result r = MasteryCalculator.calculate(e.getValue());
            Diagnosis d = new Diagnosis();
            d.setExamId(examId);
            d.setStudentId(studentId);
            d.setKpId(e.getKey());
            d.setMastery(BigDecimal.valueOf(r.mastery).setScale(2, RoundingMode.HALF_UP));
            d.setScoreRate(BigDecimal.valueOf(r.scoreRate).setScale(4, RoundingMode.HALF_UP));
            d.setQuestionCount(r.questionCount);
            d.setAvgDurationSec(r.avgDurationSec);
            d.setDifficultyCoverage(r.difficultyCoverage);
            d.setConfidence(r.confidence);
            d.setLevel(r.level);
            d.setErrorTypeDist(JsonUtils.toJson(r.errorTypeDist));
            d.setCreatedAt(LocalDateTime.now());
            diagnosisMapper.insert(d);
            saved.add(d);
        }
        return saved;
    }

    private String resolveErrorType(ExamSnapshotQuestion sq, Grading g, Answer a, boolean answered) {
        if (!answered) {
            return "UNANSWERED";
        }
        if (g == null || g.getFinalScore() == null) {
            return "NONE";
        }
        double full = sq.getScore();
        double score = g.getFinalScore().doubleValue();
        if (full <= 0) {
            return "NONE";
        }
        if (score >= full - 1e-6) {
            return "NONE";
        }
        if (score <= 1e-6) {
            return "BLANK".equals(sq.getType()) ? "BLANK_MISMATCH" : "WRONG";
        }
        return "PARTIAL";
    }

    // ------------------------------------------------------------------
    // 错题归集
    // ------------------------------------------------------------------

    /** 错题在阅卷完成后自动归集，按知识点分组；归因描述由模型给出，不参与掌握度计算。 */
    @Transactional
    public void collectWrongItems(Long examId, ExamSession session) {
        List<ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(examId);
        Map<Long, Grading> gradingMap = gradingMapper.selectList(new LambdaQueryWrapper<Grading>()
                        .eq(Grading::getSessionId, session.getId()))
                .stream().collect(Collectors.toMap(Grading::getQuestionId, g -> g));
        Map<Long, ExamSnapshotAnswer> stdMap = examService.snapshotAnswers(examId);
        Map<Long, Answer> answerMap = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                        .eq(Answer::getSessionId, session.getId()))
                .stream().collect(Collectors.toMap(Answer::getQuestionId, a -> a));
        Map<Long, String> kpNames = knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));

        for (ExamSnapshotQuestion sq : snapshot) {
            Grading g = gradingMap.get(sq.getQuestionId());
            if (g == null || g.getFinalScore() == null) {
                continue;
            }
            if (g.getFinalScore().doubleValue() >= sq.getScore() - 1e-6) {
                wrongItemMapper.delete(new LambdaQueryWrapper<WrongItem>()
                        .eq(WrongItem::getStudentId, session.getStudentId())
                        .eq(WrongItem::getQuestionId, sq.getQuestionId())
                        .eq(WrongItem::getExamId, examId));
                continue; // 满分不算错题
            }
            Long primaryKp = primaryKpOf(sq);
            if (primaryKp == null) {
                continue;
            }

            WrongItem existing = wrongItemMapper.selectOne(new LambdaQueryWrapper<WrongItem>()
                    .eq(WrongItem::getStudentId, session.getStudentId())
                    .eq(WrongItem::getQuestionId, sq.getQuestionId())
                    .eq(WrongItem::getExamId, examId)
                    .last("LIMIT 1"));
            if (existing != null) {
                continue;
            }

            WrongItem w = new WrongItem();
            w.setStudentId(session.getStudentId());
            w.setQuestionId(sq.getQuestionId());
            w.setExamId(examId);
            w.setKpId(primaryKp);
            w.setMasteredFlag(false);
            w.setCreatedAt(LocalDateTime.now());

            // 归因层：模型只影响归因描述，不影响掌握度数值；调用失败时归因段落为空
            try {
                Answer a = answerMap.get(sq.getQuestionId());
                ExamSnapshotAnswer std = stdMap.get(sq.getQuestionId());
                ModelGateway.AttributionInput input = new ModelGateway.AttributionInput();
                input.stem = sq.getStem();
                input.correctAnswer = std == null ? null : asText(std.getAnswer());
                input.studentAnswer = a == null ? null : asText(a.getContent());
                input.kpName = kpNames.get(primaryKp);
                input.errorType = resolveErrorType(sq, g, a, a != null && a.getContent() != null);
                w.setAttribution(modelGateway.attributeError(input));
            } catch (Exception e) {
                log.warn("错误归因失败 questionId={}", sq.getQuestionId(), e);
                w.setAttribution(null);
            }
            wrongItemMapper.insert(w);
        }
    }

    private Long primaryKpOf(ExamSnapshotQuestion sq) {
        List<Map<String, Object>> rels = JsonUtils.toObj(sq.getKpRelations(), List.class);
        if (rels == null || rels.isEmpty()) {
            return null;
        }
        for (Object o : rels) {
            if (o instanceof Map<?, ?> m && Boolean.TRUE.equals(m.get("isPrimary"))) {
                Object id = m.get("kpId");
                return id instanceof Number n ? n.longValue() : null;
            }
        }
        Object id = rels.get(0).get("kpId");
        return id instanceof Number n ? n.longValue() : null;
    }

    private String asText(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        Object v = JsonUtils.toAny(json);
        if (v instanceof List<?> list) {
            return list.stream().map(String::valueOf).collect(Collectors.joining("；"));
        }
        return String.valueOf(v);
    }

    // ------------------------------------------------------------------
    // 报告
    // ------------------------------------------------------------------

    /**
     * 表 6-2：GET /api/diagnosis/student/{id} 获取学生诊断报告。
     * 权限：本人 / 教师。
     */
    public Map<String, Object> studentReport(Long studentId, Long examId) {
        CurrentUser user = UserContext.require();
        dataScopeService.assertStudentReadable(user, studentId);

        SysUser student = sysUserMapper.selectById(studentId);
        if (student == null) {
            throw BizException.notFound("学生不存在");
        }

        LambdaQueryWrapper<Diagnosis> qw = new LambdaQueryWrapper<Diagnosis>()
                .eq(Diagnosis::getStudentId, studentId);
        if (examId != null) {
            qw.eq(Diagnosis::getExamId, examId);
        }
        List<Diagnosis> list = diagnosisMapper.selectList(qw.orderByDesc(Diagnosis::getExamId));
        if (list.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("studentId", studentId);
            empty.put("studentName", student.getRealName());
            empty.put("examId", examId);
            empty.put("items", Collections.emptyList());
            empty.put("weakItems", Collections.emptyList());
            empty.put("notice", "暂无诊断数据");
            return empty;
        }

        Long targetExamId = examId != null ? examId : list.get(0).getExamId();
        List<Diagnosis> items = list.stream()
                .filter(d -> Objects.equals(d.getExamId(), targetExamId))
                .collect(Collectors.toList());

        Map<Long, String> kpNames = knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Diagnosis d : items) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("kpId", d.getKpId());
            row.put("kpName", kpNames.get(d.getKpId()));
            row.put("mastery", d.getMastery());
            row.put("level", d.getLevel());
            row.put("levelLabel", MasteryLevel.valueOf(d.getLevel()).getLabel());
            row.put("confidence", d.getConfidence());
            row.put("confidenceLabel", Confidence.valueOf(d.getConfidence()).getLabel());
            row.put("scoreRate", d.getScoreRate());
            row.put("questionCount", d.getQuestionCount());
            row.put("avgDurationSec", d.getAvgDurationSec());
            row.put("difficultyCoverage", d.getDifficultyCoverage());
            row.put("errorTypeDist", JsonUtils.toObj(d.getErrorTypeDist(), Map.class));
            rows.add(row);
        }

        // 薄弱项识别：低于阈值的知识点并排序（未掌握排在首位）
        List<Map<String, Object>> weak = rows.stream()
                .filter(r -> ((BigDecimal) r.get("mastery")).doubleValue() < WEAK_THRESHOLD)
                .collect(Collectors.toList());
        weak.sort((a, b) -> {
            int ra = MasteryCalculator.levelRank((String) a.get("level"));
            int rb = MasteryCalculator.levelRank((String) b.get("level"));
            if (ra != rb) {
                return Integer.compare(ra, rb);
            }
            int c = ((BigDecimal) a.get("mastery")).compareTo((BigDecimal) b.get("mastery"));
            if (c != 0) {
                return c;
            }
            return Long.compare((Long) a.get("kpId"), (Long) b.get("kpId"));
        });

        boolean lowConfidence = rows.stream()
                .anyMatch(r -> "LOW".equals(r.get("confidence")));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("studentId", studentId);
        result.put("studentName", student.getRealName());
        result.put("examId", targetExamId);
        if (student.getClassId() != null && Boolean.TRUE.equals(examService.requireExam(targetExamId).getScorePublished())) {
            // 同场、同班、有成绩的学生参与排名。并列同名次，只返回汇总值。
            List<Long> classmates = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                            .select(SysUser::getId)
                            .eq(SysUser::getRole, "STUDENT").eq(SysUser::getClassId, student.getClassId()))
                    .stream().map(SysUser::getId).toList();
            if (!classmates.isEmpty()) {
                List<ExamSession> scored = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                        .select(ExamSession::getStudentId, ExamSession::getTotalScore)
                        .eq(ExamSession::getExamId, targetExamId).in(ExamSession::getStudentId, classmates)
                        .isNotNull(ExamSession::getTotalScore));
                scored.stream().filter(s -> studentId.equals(s.getStudentId())).findFirst().ifPresent(mine -> {
                    result.put("classSize", scored.size());
                    result.put("classRank", 1 + scored.stream()
                            .filter(s -> s.getTotalScore().compareTo(mine.getTotalScore()) > 0).count());
                });
            }
        }
        result.put("items", rows);
        result.put("weakItems", weak);
        result.put("weakThreshold", WEAK_THRESHOLD);
        result.put("lowConfidence", lowConfidence);
        if (lowConfidence) {
            result.put("notice", "数据不足，仅供参考");
        }
        return result;
    }

    /**
     * 表 6-2：GET /api/diagnosis/class/{id} 获取班级诊断报告。
     * 输出知识点平均掌握度、掌握度分布直方图、与年级均值的对比、以及错误集中的题目清单。
     */
    public Map<String, Object> classReport(Long classId, Long examId) {
        CurrentUser user = UserContext.require();
        dataScopeService.assertClassReadable(user, classId);

        List<SysUser> students = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getClassId, classId)
                .eq(SysUser::getRole, "STUDENT"));
        if (students.isEmpty()) {
            Map<String, Object> empty = new LinkedHashMap<>();
            empty.put("classId", classId);
            empty.put("studentCount", 0);
            empty.put("items", Collections.emptyList());
            return empty;
        }
        List<Long> studentIds = students.stream().map(SysUser::getId).toList();

        LambdaQueryWrapper<Diagnosis> qw = new LambdaQueryWrapper<Diagnosis>()
                .in(Diagnosis::getStudentId, studentIds);
        if (examId != null) {
            qw.eq(Diagnosis::getExamId, examId);
        }
        List<Diagnosis> list = diagnosisMapper.selectList(qw.orderByDesc(Diagnosis::getExamId));
        Long targetExamId = examId != null ? examId
                : (list.isEmpty() ? null : list.get(0).getExamId());
        final Long finalExamId = targetExamId;
        if (finalExamId != null) {
            list = list.stream().filter(d -> Objects.equals(d.getExamId(), finalExamId)).toList();
        }

        Map<Long, String> kpNames = knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));

        // 知识点平均掌握度
        Map<Long, List<Diagnosis>> byKp = list.stream()
                .collect(Collectors.groupingBy(Diagnosis::getKpId, LinkedHashMap::new, Collectors.toList()));
        List<Map<String, Object>> kpRows = new ArrayList<>();
        for (Map.Entry<Long, List<Diagnosis>> e : byKp.entrySet()) {
            double avg = e.getValue().stream().mapToDouble(d -> d.getMastery().doubleValue()).average().orElse(0);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("kpId", e.getKey());
            row.put("kpName", kpNames.get(e.getKey()));
            row.put("avgMastery", BigDecimal.valueOf(avg).setScale(2, RoundingMode.HALF_UP));
            row.put("studentCount", e.getValue().size());
            row.put("lowConfidenceCount", e.getValue().stream()
                    .filter(d -> "LOW".equals(d.getConfidence())).count());
            kpRows.add(row);
        }
        kpRows.sort((a, b) -> ((BigDecimal) a.get("avgMastery")).compareTo((BigDecimal) b.get("avgMastery")));

        // 掌握度分布直方图
        Map<String, Integer> histogram = new LinkedHashMap<>();
        for (MasteryLevel level : MasteryLevel.values()) {
            histogram.put(level.name(), 0);
        }
        for (Diagnosis d : list) {
            histogram.merge(d.getLevel(), 1, Integer::sum);
        }

        // 与年级均值的对比
        Map<String, Object> gradeCompare = new LinkedHashMap<>();
        if (finalExamId != null) {
            List<SysUser> gradeStudents = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getGradeId, students.get(0).getGradeId())
                    .eq(SysUser::getRole, "STUDENT"));
            List<Long> gradeIds = gradeStudents.stream().map(SysUser::getId).toList();
            if (!gradeIds.isEmpty()) {
                List<Diagnosis> gradeList = diagnosisMapper.selectList(new LambdaQueryWrapper<Diagnosis>()
                        .eq(Diagnosis::getExamId, finalExamId)
                        .in(Diagnosis::getStudentId, gradeIds));
                double classAvg = list.stream().mapToDouble(d -> d.getMastery().doubleValue())
                        .average().orElse(0);
                double gradeAvg = gradeList.stream().mapToDouble(d -> d.getMastery().doubleValue())
                        .average().orElse(0);
                gradeCompare.put("classAvgMastery",
                        BigDecimal.valueOf(classAvg).setScale(2, RoundingMode.HALF_UP));
                gradeCompare.put("gradeAvgMastery",
                        BigDecimal.valueOf(gradeAvg).setScale(2, RoundingMode.HALF_UP));
                gradeCompare.put("diff", BigDecimal.valueOf(classAvg - gradeAvg)
                        .setScale(2, RoundingMode.HALF_UP));
            }
        }

        // 错误集中的题目清单
        List<Map<String, Object>> errorQuestions = errorConcentratedQuestions(finalExamId, studentIds);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("classId", classId);
        result.put("examId", finalExamId);
        result.put("studentCount", students.size());
        result.put("diagnosedStudentCount", list.stream().map(Diagnosis::getStudentId).distinct().count());
        result.put("knowledgePoints", kpRows);
        result.put("masteryHistogram", histogram);
        result.put("gradeCompare", gradeCompare);
        result.put("errorConcentratedQuestions", errorQuestions);
        return result;
    }

    /** 错误集中的题目清单：按错误率降序。 */
    private List<Map<String, Object>> errorConcentratedQuestions(Long examId, List<Long> studentIds) {
        if (examId == null || studentIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .in(ExamSession::getStudentId, studentIds));
        if (sessions.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> sessionIds = sessions.stream().map(ExamSession::getId).toList();
        List<Grading> gradings = gradingMapper.selectList(new LambdaQueryWrapper<Grading>()
                .in(Grading::getSessionId, sessionIds)
                .isNotNull(Grading::getFinalScore));

        Map<Long, List<Grading>> byQuestion = gradings.stream()
                .collect(Collectors.groupingBy(Grading::getQuestionId));
        Map<Long, ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(examId).stream()
                .collect(Collectors.toMap(ExamSnapshotQuestion::getQuestionId, s -> s));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<Long, List<Grading>> e : byQuestion.entrySet()) {
            ExamSnapshotQuestion sq = snapshot.get(e.getKey());
            if (sq == null) {
                continue;
            }
            int total = e.getValue().size();
            int wrong = (int) e.getValue().stream()
                    .filter(g -> g.getFinalScore().doubleValue() < sq.getScore() - 1e-6).count();
            double errorRate = total == 0 ? 0 : (double) wrong / total;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("questionId", e.getKey());
            row.put("seq", sq.getSeq());
            row.put("stem", sq.getStem());
            row.put("type", sq.getType());
            row.put("answerCount", total);
            row.put("wrongCount", wrong);
            row.put("errorRate", BigDecimal.valueOf(errorRate).setScale(4, RoundingMode.HALF_UP));
            rows.add(row);
        }
        rows.sort((a, b) -> ((BigDecimal) b.get("errorRate")).compareTo((BigDecimal) a.get("errorRate")));
        return rows;
    }

    // ------------------------------------------------------------------
    // 错题本
    // ------------------------------------------------------------------

    /** 表 6-2：GET /api/wrong-items 错题列表，权限为学生本人。 */
    public Map<String, Object> wrongItems(Long studentId, Long kpId, Boolean mastered, Long examId) {
        CurrentUser user = UserContext.require();
        if (user.isStudent()) {
            if (studentId != null && !Objects.equals(user.getId(), studentId)) {
                dataScopeService.assertStudentReadable(user, studentId);
            }
            studentId = user.getId();
        } else {
            dataScopeService.assertStudentReadable(user, studentId);
        }

        LambdaQueryWrapper<WrongItem> qw = new LambdaQueryWrapper<WrongItem>()
                .eq(WrongItem::getStudentId, studentId);
        if (kpId != null) {
            qw.eq(WrongItem::getKpId, kpId);
        }
        if (mastered != null) {
            qw.eq(WrongItem::getMasteredFlag, mastered);
        }
        if (examId != null) {
            qw.eq(WrongItem::getExamId, examId);
        }
        qw.orderByDesc(WrongItem::getId);
        List<WrongItem> items = wrongItemMapper.selectList(qw);

        Map<Long, String> kpNames = knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));

        List<Map<String, Object>> rows = new ArrayList<>();
        for (WrongItem w : items) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", w.getId());
            row.put("questionId", w.getQuestionId());
            row.put("examId", w.getExamId());
            row.put("kpId", w.getKpId());
            row.put("kpName", kpNames.get(w.getKpId()));
            row.put("masteredFlag", w.getMasteredFlag());
            row.put("attribution", w.getAttribution());
            row.put("createdAt", w.getCreatedAt());
            rows.add(row);
        }

        // 按知识点分组
        Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String key = String.valueOf(row.get("kpName"));
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("studentId", studentId);
        result.put("total", rows.size());
        result.put("pendingCount", rows.stream().filter(r -> !Boolean.TRUE.equals(r.get("masteredFlag"))).count());
        result.put("items", rows);
        result.put("groupedByKp", grouped);
        return result;
    }

    /** 学生可将错题标记为已掌握；标记后不再出现在待练列表，但仍保留在错题本中可查。 */
    @Transactional
    public WrongItem markMastered(Long id, boolean mastered) {
        CurrentUser user = UserContext.require();
        WrongItem w = wrongItemMapper.selectById(id);
        if (w == null) {
            throw BizException.notFound("错题不存在");
        }
        if (!Objects.equals(w.getStudentId(), user.getId())) {
            dataScopeService.assertStudentReadable(user, w.getStudentId());
            throw BizException.forbidden("只能标记本人的错题");
        }
        w.setMasteredFlag(mastered);
        wrongItemMapper.updateById(w);
        auditService.record("WRONG_ITEM_MARK", "WRONG_ITEM", id, Map.of("mastered", mastered));
        return w;
    }

    /** 错题详情（含题目内容与解析）。 */
    public Map<String, Object> wrongItemDetail(Long id) {
        WrongItem w = wrongItemMapper.selectById(id);
        if (w == null) {
            throw BizException.notFound("错题不存在");
        }
        CurrentUser user = UserContext.require();
        dataScopeService.assertStudentReadable(user, w.getStudentId());

        ExamSnapshotQuestion sq = examService.snapshotQuestions(w.getExamId()).stream()
                .filter(s -> Objects.equals(s.getQuestionId(), w.getQuestionId()))
                .findFirst().orElse(null);
        ExamSnapshotAnswer std = examService.snapshotAnswers(w.getExamId()).get(w.getQuestionId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", w.getId());
        result.put("questionId", w.getQuestionId());
        result.put("examId", w.getExamId());
        result.put("kpId", w.getKpId());
        result.put("masteredFlag", w.getMasteredFlag());
        ExamSession session = examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getStudentId, w.getStudentId()).eq(ExamSession::getExamId, w.getExamId()));
        if (session != null) {
            Answer answer = answerMapper.selectOne(new LambdaQueryWrapper<Answer>()
                    .eq(Answer::getSessionId, session.getId()).eq(Answer::getQuestionId, w.getQuestionId()));
            result.put("myAnswer", answer == null ? null : JsonUtils.toAny(answer.getContent()));
        }
        result.put("attribution", w.getAttribution());
        if (sq != null) {
            result.put("stem", sq.getStem());
            result.put("type", sq.getType());
            result.put("options", JsonUtils.toAny(sq.getOptions()));
            result.put("score", sq.getScore());
        }
        if (std != null) {
            result.put("standardAnswer", JsonUtils.toAny(std.getAnswer()));
            result.put("analysis", std.getAnalysis());
        }
        return result;
    }

    /** 读取诊断记录（供练习模块使用）。 */
    public List<Diagnosis> diagnosesOf(Long examId, Long studentId) {
        return diagnosisMapper.selectList(new LambdaQueryWrapper<Diagnosis>()
                .eq(Diagnosis::getExamId, examId)
                .eq(Diagnosis::getStudentId, studentId));
    }

    public List<Diagnosis> latestDiagnoses(Long studentId) {
        List<Diagnosis> all = diagnosisMapper.selectList(new LambdaQueryWrapper<Diagnosis>()
                .eq(Diagnosis::getStudentId, studentId)
                .orderByDesc(Diagnosis::getExamId));
        if (all.isEmpty()) {
            return Collections.emptyList();
        }
        Long latestExam = all.get(0).getExamId();
        return all.stream().filter(d -> Objects.equals(d.getExamId(), latestExam)).toList();
    }

    /** 薄弱知识点 id 列表（掌握度低于阈值）。 */
    public List<Long> weakKpIds(Long studentId, Long examId) {
        List<Diagnosis> list = examId == null ? latestDiagnoses(studentId)
                : diagnosesOf(examId, studentId);
        return list.stream()
                .filter(d -> d.getMastery().doubleValue() < WEAK_THRESHOLD)
                .sorted((a, b) -> {
                    int ra = MasteryCalculator.levelRank(a.getLevel());
                    int rb = MasteryCalculator.levelRank(b.getLevel());
                    if (ra != rb) {
                        return Integer.compare(ra, rb);
                    }
                    int c = a.getMastery().compareTo(b.getMastery());
                    return c != 0 ? c : Long.compare(a.getKpId(), b.getKpId());
                })
                .map(Diagnosis::getKpId).toList();
    }

    /** 某学生的全部错题（练习模块使用）。 */
    public List<WrongItem> wrongItemsOf(Long studentId, Long kpId, boolean onlyPending) {
        LambdaQueryWrapper<WrongItem> qw = new LambdaQueryWrapper<WrongItem>()
                .eq(WrongItem::getStudentId, studentId);
        if (kpId != null) {
            qw.eq(WrongItem::getKpId, kpId);
        }
        if (onlyPending) {
            qw.eq(WrongItem::getMasteredFlag, false);
        }
        return wrongItemMapper.selectList(qw);
    }

    /** 已做过的题目 id（错题重练优先选择未做过的题目）。 */
    public Set<Long> answeredQuestionIds(Long studentId) {
        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getStudentId, studentId));
        if (sessions.isEmpty()) {
            return Collections.emptySet();
        }
        List<Long> sessionIds = sessions.stream().map(ExamSession::getId).toList();
        return answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                        .in(Answer::getSessionId, sessionIds))
                .stream().map(Answer::getQuestionId).collect(Collectors.toSet());
    }

    /** 诊断结果查询（供统计与练习使用）。 */
    public List<Diagnosis> allDiagnoses(Long examId) {
        LambdaQueryWrapper<Diagnosis> qw = new LambdaQueryWrapper<>();
        if (examId != null) {
            qw.eq(Diagnosis::getExamId, examId);
        }
        return diagnosisMapper.selectList(qw);
    }
}
