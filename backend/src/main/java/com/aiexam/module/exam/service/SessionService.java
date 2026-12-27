package com.aiexam.module.exam.service;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.FlowStatus;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.module.exam.dto.ExamPaperVO;
import com.aiexam.module.exam.entity.Answer;
import com.aiexam.module.exam.entity.BehaviorLog;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.entity.ExamSession;
import com.aiexam.module.exam.entity.ExamSnapshotAnswer;
import com.aiexam.module.exam.entity.ExamSnapshotQuestion;
import com.aiexam.module.exam.mapper.AnswerMapper;
import com.aiexam.module.exam.mapper.BehaviorLogMapper;
import com.aiexam.module.exam.mapper.ExamSessionMapper;
import com.aiexam.module.grading.service.GradingService;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.org.service.StatusLogService;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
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
 * 作答会话服务（FR-03-02 在线作答、FR-03-03 防作弊控制、FR-03-04 交卷与补交）。
 *
 * 作答时长与考试窗口分离：学生可在窗口内任一时点开始，从开始计时起算作答时长。
 * 答案在每次变更后自动保存，保存粒度为单题；交卷时做一次全量校验。
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);
    /** 心跳中断超过 60 秒视为断网 */
    private static final long OFFLINE_THRESHOLD_SEC = 60;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TransactionTemplate transactions;
    private final ExamSessionMapper examSessionMapper;
    private final AnswerMapper answerMapper;
    private final BehaviorLogMapper behaviorLogMapper;
    private final ExamService examService;
    private final GradingService gradingService;
    private final DataScopeService dataScopeService;
    private final AuditService auditService;
    private final StatusLogService statusLogService;

    public SessionService(TransactionTemplate transactions, ExamSessionMapper examSessionMapper,
                          AnswerMapper answerMapper,
                          BehaviorLogMapper behaviorLogMapper,
                          ExamService examService,
                          GradingService gradingService,
                          DataScopeService dataScopeService,
                          AuditService auditService,
                          StatusLogService statusLogService) {
        this.transactions = transactions;
        this.examSessionMapper = examSessionMapper;
        this.answerMapper = answerMapper;
        this.behaviorLogMapper = behaviorLogMapper;
        this.examService = examService;
        this.gradingService = gradingService;
        this.dataScopeService = dataScopeService;
        this.auditService = auditService;
        this.statusLogService = statusLogService;
    }

    // ------------------------------------------------------------------
    // 开始作答
    // ------------------------------------------------------------------

    /** 学生在窗口内任一时点开始，从开始计时起算作答时长。 */
    @Transactional
    public ExamSession startSession(Long examId) {
        CurrentUser user = UserContext.require();
        if (!user.isStudent()) {
            throw BizException.forbidden("仅学生可开始作答");
        }
        Exam exam = examService.lockExam(examId);
        if (Boolean.TRUE.equals(exam.getScorePublished())) throw BizException.conflict("成绩已发布，考试已关闭");
        examService.assertStudentInExamClasses(examId, user.getClassId());

        LocalDateTime now = LocalDateTime.now();
        if (now.isBefore(exam.getStartAt())) {
            throw BizException.conflict("考试尚未开始");
        }
        if (!now.isBefore(exam.getEndAt())) {
            throw BizException.conflict("考试窗口已结束");
        }

        ExamSession existing = examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .eq(ExamSession::getStudentId, user.getId())
                .last("LIMIT 1"));
        if (existing != null) {
            // 断线续答：返回已有会话
            return existing;
        }

        List<ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(examId);
        if (snapshot.isEmpty()) {
            throw BizException.conflict("考试试卷快照不存在");
        }

        // 同一场考试题目顺序随机化
        List<Long> questionOrder = new ArrayList<>(snapshot.stream()
                .map(ExamSnapshotQuestion::getQuestionId).toList());
        Collections.shuffle(questionOrder, RANDOM);

        // 选项顺序随机化（判断题不乱序）
        Map<String, List<String>> optionOrder = new LinkedHashMap<>();
        for (ExamSnapshotQuestion sq : snapshot) {
            QuestionType type = QuestionType.of(sq.getType());
            if (type != QuestionType.SINGLE && type != QuestionType.MULTI) {
                continue;
            }
            List<QuestionSaveRequest.Option> opts =
                    JsonUtils.toList(sq.getOptions(), QuestionSaveRequest.Option.class);
            List<String> keys = new ArrayList<>(opts.stream()
                    .map(QuestionSaveRequest.Option::getKey).toList());
            Collections.shuffle(keys, RANDOM);
            optionOrder.put(String.valueOf(sq.getQuestionId()), keys);
        }

        ExamSession session = new ExamSession();
        session.setExamId(examId);
        session.setStudentId(user.getId());
        session.setStartedAt(now);
        session.setDeadlineAt(now.plusMinutes(exam.getDuration()));
        session.setStatus("IN_PROGRESS");
        session.setQuestionOrder(JsonUtils.toJson(questionOrder));
        session.setOptionOrder(JsonUtils.toJson(optionOrder));
        session.setLastHeartbeatAt(now);
        session.setOfflineSeconds(0);
        session.setClientIp(AuditService.RequestContextHolder.currentIp());
        examSessionMapper.insert(session);

        statusLogService.log("SESSION", session.getId(), null, FlowStatus.IN_PROGRESS.name(), "开始作答");
        auditService.record("SESSION_START", "SESSION", session.getId(),
                Map.of("examId", examId, "deadline", session.getDeadlineAt().toString()));

        if (FlowStatus.PUBLISHED.name().equals(exam.getStatus())) {
            examService.updateStatus(examId, FlowStatus.IN_PROGRESS.name(), "首个学生开始作答");
        }
        return session;
    }

    // ------------------------------------------------------------------
    // 获取作答试卷
    // ------------------------------------------------------------------

    /**
     * 表 6-2：GET /api/exams/{id}/paper 获取作答试卷（含快照）。
     * 未到开始时间不返回试卷内容，仅返回考试基本信息（AC-20）。
     * 作答接口不返回答案字段。
     */
    public ExamPaperVO getPaperForAnswer(Long examId) {
        CurrentUser user = UserContext.require();
        Exam exam = examService.requireReadable(examId);
        LocalDateTime now = LocalDateTime.now();

        ExamPaperVO vo = new ExamPaperVO();
        vo.setExamId(exam.getId());
        vo.setTitle(exam.getTitle());
        vo.setStartAt(exam.getStartAt());
        vo.setEndAt(exam.getEndAt());
        vo.setDuration(exam.getDuration());
        vo.setAllowEarlySubmit(exam.getAllowEarlySubmit());
        vo.setProctorEnabled(exam.getProctorEnabled());
        vo.setServerTime(now);

        if (!user.isStudent()) {
            // 教师查看试卷内容用于核对，走教师权限
            vo.setContentAvailable(false);
            vo.setUnavailableReason("仅参考学生可获取作答试卷");
            return vo;
        }

        examService.assertStudentInExamClasses(examId, user.getClassId());

        if (now.isBefore(exam.getStartAt())) {
            vo.setContentAvailable(false);
            vo.setUnavailableReason("考试尚未开始，暂不提供试卷内容");
            return vo;
        }

        ExamSession session = examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .eq(ExamSession::getStudentId, user.getId())
                .last("LIMIT 1"));
        if (session == null) {
            vo.setContentAvailable(false);
            vo.setUnavailableReason("尚未开始作答");
            return vo;
        }

        vo.setSessionId(session.getId());
        vo.setStartedAt(session.getStartedAt());
        vo.setDeadlineAt(session.getDeadlineAt());
        vo.setSessionStatus(session.getStatus());
        long remaining = Math.max(0, (Duration.between(now, session.getDeadlineAt()).toMillis() + 999) / 1000);
        vo.setRemainingSeconds(remaining);
        if (!"IN_PROGRESS".equals(session.getStatus()) || !now.isBefore(session.getDeadlineAt())) {
            vo.setContentAvailable(false);
            vo.setUnavailableReason("作答已结束，请返回考试列表查看交卷状态");
            return vo;
        }

        List<ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(examId);
        int totalScore = snapshot.stream().mapToInt(ExamSnapshotQuestion::getScore).sum();
        vo.setTotalScore(totalScore);

        Map<Long, List<String>> optionOrder = readOptionOrder(session);
        List<Long> questionOrder = readQuestionOrder(session);
        Map<Long, ExamSnapshotQuestion> byId = snapshot.stream()
                .collect(Collectors.toMap(ExamSnapshotQuestion::getQuestionId, s -> s));

        List<Long> displayOrder = questionOrder.isEmpty()
                ? snapshot.stream().map(ExamSnapshotQuestion::getQuestionId).toList()
                : questionOrder;
        // 快照中新增但不在顺序表中的题目追加在末尾
        for (ExamSnapshotQuestion sq : snapshot) {
            if (!displayOrder.contains(sq.getQuestionId())) {
                displayOrder = new ArrayList<>(displayOrder);
                displayOrder.add(sq.getQuestionId());
            }
        }

        int seq = 1;
        for (Long qid : displayOrder) {
            ExamSnapshotQuestion sq = byId.get(qid);
            if (sq == null) {
                continue;
            }
            ExamPaperVO.QuestionItem item = new ExamPaperVO.QuestionItem();
            item.setQuestionId(qid);
            item.setSeq(seq++);
            item.setScore(sq.getScore());
            item.setType(sq.getType());
            item.setTypeLabel(QuestionType.of(sq.getType()).getLabel());
            item.setStem(sq.getStem());
            item.setDifficulty(sq.getDifficulty());

            List<QuestionSaveRequest.Option> opts =
                    JsonUtils.toList(sq.getOptions(), QuestionSaveRequest.Option.class);
            List<String> order = optionOrder.get(qid);
            if (order != null && !order.isEmpty()) {
                Map<String, String> contentByKey = opts.stream()
                        .collect(Collectors.toMap(QuestionSaveRequest.Option::getKey,
                                o -> o.getContent() == null ? "" : o.getContent(),
                                (a, b) -> a));
                int idx = 0;
                for (String originalKey : order) {
                    ExamPaperVO.QuestionItem.Option o = new ExamPaperVO.QuestionItem.Option();
                    o.setKey(String.valueOf((char) ('A' + idx)));
                    o.setContent(contentByKey.get(originalKey));
                    item.getOptions().add(o);
                    idx++;
                }
            } else {
                for (QuestionSaveRequest.Option src : opts) {
                    ExamPaperVO.QuestionItem.Option o = new ExamPaperVO.QuestionItem.Option();
                    o.setKey(src.getKey());
                    o.setContent(src.getContent());
                    item.getOptions().add(o);
                }
            }
            vo.getQuestions().add(item);
        }

        vo.setContentAvailable(true);
        return vo;
    }

    // ------------------------------------------------------------------
    // 保存答案（增量）
    // ------------------------------------------------------------------

    /**
     * 表 6-2：POST /api/sessions/{id}/answers 提交单题答案。
     * 保存粒度为单题，只提交增量（题号与答案）。
     */
    @Transactional
    public Answer saveAnswer(Long sessionId, Long questionId, Object content,
                             Boolean marked, Integer durationSec) {
        ExamSession session = lockOwnSession(sessionId);
        assertAnswering(session);

        ExamSnapshotQuestion sq = examService.snapshotQuestion(session.getExamId(), questionId);

        Object normalized = translateToOriginal(session, sq, content);

        Answer answer = answerMapper.selectOne(new LambdaQueryWrapper<Answer>()
                .eq(Answer::getSessionId, sessionId)
                .eq(Answer::getQuestionId, questionId)
                .last("LIMIT 1"));
        if (answer == null) {
            answer = new Answer();
            answer.setSessionId(sessionId);
            answer.setQuestionId(questionId);
            answer.setMarked(false);
            answer.setDurationSec(0);
        }
        if (content != null) {
            answer.setContent(JsonUtils.toJson(normalized));
            answer.setAnsweredAt(LocalDateTime.now());
        }
        if (marked != null) {
            answer.setMarked(marked);
        }
        if (durationSec != null && durationSec >= 0) {
            answer.setDurationSec(durationSec);
        }
        if (answer.getId() == null) {
            answerMapper.insert(answer);
        } else {
            answerMapper.updateById(answer);
        }
        return answer;
    }

    /** 把客户端提交的显示标识还原为原题选项标识。 */
    private Object translateToOriginal(ExamSession session, ExamSnapshotQuestion sq, Object content) {
        if (content == null) {
            return null;
        }
        QuestionType type = QuestionType.of(sq.getType());
        if (type != QuestionType.SINGLE && type != QuestionType.MULTI) {
            return content;
        }
        Map<Long, List<String>> optionOrder = readOptionOrder(session);
        List<String> order = optionOrder.get(sq.getQuestionId());
        if (order == null || order.isEmpty()) {
            return content;
        }
        if (type == QuestionType.SINGLE) {
            String displayKey = String.valueOf(content).trim().toUpperCase();
            int idx = displayKey.isEmpty() ? -1 : displayKey.charAt(0) - 'A';
            if (idx < 0 || idx >= order.size()) {
                return content;
            }
            return order.get(idx);
        }
        List<String> displayKeys = toStringList(content);
        List<String> original = new ArrayList<>();
        for (String dk : displayKeys) {
            String key = dk == null ? "" : dk.trim().toUpperCase();
            if (key.isEmpty()) {
                continue;
            }
            int idx = key.charAt(0) - 'A';
            if (idx >= 0 && idx < order.size()) {
                original.add(order.get(idx));
            } else {
                original.add(dk);
            }
        }
        return original;
    }

    // ------------------------------------------------------------------
    // 心跳
    // ------------------------------------------------------------------

    /**
     * 表 6-2：POST /api/sessions/{id}/heartbeat 作答心跳。
     * 心跳中断超过 60 秒记为断网，累加离线时长。
     */
    @Transactional
    public Map<String, Object> heartbeat(Long sessionId) {
        ExamSession session = lockOwnSession(sessionId);
        LocalDateTime now = LocalDateTime.now();
        if (session.getLastHeartbeatAt() != null) {
            long gap = Duration.between(session.getLastHeartbeatAt(), now).getSeconds();
            if (gap > OFFLINE_THRESHOLD_SEC) {
                session.setOfflineSeconds((session.getOfflineSeconds() == null ? 0 : session.getOfflineSeconds())
                        + (int) (gap - OFFLINE_THRESHOLD_SEC));
                BehaviorLog bl = new BehaviorLog();
                bl.setSessionId(sessionId);
                bl.setType("OFFLINE");
                bl.setDetail(JsonUtils.toJson(Map.of("gapSeconds", gap)));
                bl.setOccurredAt(now);
                behaviorLogMapper.insert(bl);
            }
        }
        session.setLastHeartbeatAt(now);
        examSessionMapper.updateById(session);

        long remaining = Math.max(0, (Duration.between(now, session.getDeadlineAt()).toMillis() + 999) / 1000);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", sessionId);
        result.put("serverTime", now);
        result.put("remainingSeconds", remaining);
        result.put("status", session.getStatus());
        return result;
    }

    // ------------------------------------------------------------------
    // 交卷
    // ------------------------------------------------------------------

    /**
     * 表 6-2：POST /api/sessions/{id}/submit 交卷。
     * 所有写接口需幂等，交卷接口尤其需要：以首次成功提交为准，后续请求幂等返回。
     * 交卷时做一次全量校验，将客户端暂存的答案与服务端记录比对，冲突时以客户端为准并记录差异。
     */
    @Transactional
    public Map<String, Object> submit(Long sessionId, List<AnswerPayload> clientAnswers, String submitType) {
        ExamSession session = lockOwnSession(sessionId);

        // 幂等：已交卷则直接返回
        if (!"IN_PROGRESS".equals(session.getStatus())) {
            Map<String, Object> idempotent = new LinkedHashMap<>();
            idempotent.put("sessionId", session.getId());
            idempotent.put("status", session.getStatus());
            idempotent.put("submittedAt", session.getSubmittedAt());
            idempotent.put("submitType", session.getSubmitType());
            idempotent.put("idempotent", true);
            return idempotent;
        }

        boolean expired = !LocalDateTime.now().isBefore(session.getDeadlineAt());
        if (expired) {
            submitType = "AUTO";
            clientAnswers = null; // 到时只采用截止前已落库的答案
        } else if (!Boolean.TRUE.equals(examService.requireExam(session.getExamId()).getAllowEarlySubmit())) {
            throw BizException.conflict("本场考试不允许提前交卷，到时将自动提交");
        }
        List<Answer> serverAnswers = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                .eq(Answer::getSessionId, sessionId));
        Map<Long, Answer> serverMap = serverAnswers.stream()
                .collect(Collectors.toMap(Answer::getQuestionId, a -> a));
        Map<Long, ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(session.getExamId())
                .stream().collect(Collectors.toMap(ExamSnapshotQuestion::getQuestionId, s -> s));

        List<Map<String, Object>> diffs = new ArrayList<>();
        if (clientAnswers != null) {
            for (AnswerPayload payload : clientAnswers) {
                ExamSnapshotQuestion sq = snapshot.get(payload.questionId);
                if (sq == null) {
                    continue;
                }
                Object normalized = translateToOriginal(session, sq, payload.content);
                String clientJson = JsonUtils.toJson(normalized);
                Answer existing = serverMap.get(payload.questionId);
                String serverJson = existing == null ? null : existing.getContent();
                if (!Objects.equals(clientJson, serverJson)) {
                    diffs.add(Map.of(
                            "questionId", payload.questionId,
                            "server", serverJson == null ? "" : serverJson,
                            "client", clientJson == null ? "" : clientJson));
                }
                // 冲突时以客户端为准
                saveAnswerInternal(session, sq, normalized, payload.marked, payload.durationSec);
            }
        }

        session.setSubmittedAt(LocalDateTime.now());
        session.setSubmitType(submitType == null ? "MANUAL" : submitType);
        session.setStatus("SUBMITTED");
        examSessionMapper.updateById(session);

        if (!diffs.isEmpty()) {
            BehaviorLog bl = new BehaviorLog();
            bl.setSessionId(sessionId);
            bl.setType("SUBMIT_DIFF");
            bl.setDetail(JsonUtils.toJson(Map.of("diffCount", diffs.size(), "diffs", diffs)));
            bl.setOccurredAt(LocalDateTime.now());
            behaviorLogMapper.insert(bl);
        }

        statusLogService.log("SESSION", sessionId, FlowStatus.IN_PROGRESS.name(),
                FlowStatus.GRADING.name(), "交卷: " + session.getSubmitType());
        auditService.record("SESSION_SUBMIT", "SESSION", sessionId,
                Map.of("submitType", session.getSubmitType(), "diffCount", diffs.size()));

        // 交卷后即时判客观题
        gradingService.autoGradeSession(sessionId);

        Exam exam = examService.requireExam(session.getExamId());
        if (!FlowStatus.GRADING.name().equals(exam.getStatus())
                && !FlowStatus.DIAGNOSED.name().equals(exam.getStatus())
                && !FlowStatus.ARCHIVED.name().equals(exam.getStatus())) {
            examService.updateStatus(exam.getId(), FlowStatus.GRADING.name(), "学生交卷进入阅卷");
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", session.getId());
        result.put("status", session.getStatus());
        result.put("submittedAt", session.getSubmittedAt());
        result.put("submitType", session.getSubmitType());
        result.put("diffCount", diffs.size());
        result.put("idempotent", false);
        return result;
    }

    private void saveAnswerInternal(ExamSession session, ExamSnapshotQuestion sq, Object normalized,
                                    Boolean marked, Integer durationSec) {
        Answer answer = answerMapper.selectOne(new LambdaQueryWrapper<Answer>()
                .eq(Answer::getSessionId, session.getId())
                .eq(Answer::getQuestionId, sq.getQuestionId())
                .last("LIMIT 1"));
        if (answer == null) {
            answer = new Answer();
            answer.setSessionId(session.getId());
            answer.setQuestionId(sq.getQuestionId());
            answer.setMarked(false);
            answer.setDurationSec(0);
        }
        if (normalized != null) {
            answer.setContent(JsonUtils.toJson(normalized));
            answer.setAnsweredAt(LocalDateTime.now());
        }
        if (marked != null) {
            answer.setMarked(marked);
        }
        if (durationSec != null && durationSec >= 0) {
            answer.setDurationSec(durationSec);
        }
        if (answer.getId() == null) {
            answerMapper.insert(answer);
        } else {
            answerMapper.updateById(answer);
        }
    }

    /**
     * 补交补录：由教师审核通过后写回学生本地暂存的答案。
     * 调用方已完成数据范围校验，此处不再校验会话归属。
     */
    @Transactional
    public Answer saveAnswerForMakeup(Long sessionId, Long questionId, Object content,
                                      Boolean marked, Integer durationSec) {
        ExamSession session = requireSession(sessionId);
        ExamSnapshotQuestion sq = examService.snapshotQuestion(session.getExamId(), questionId);
        Object normalized = translateToOriginal(session, sq, content);
        saveAnswerInternal(session, sq, normalized, marked, durationSec);
        return answerMapper.selectOne(new LambdaQueryWrapper<Answer>()
                .eq(Answer::getSessionId, sessionId)
                .eq(Answer::getQuestionId, questionId)
                .last("LIMIT 1"));
    }

    /** 客户端提交的答案条目。 */
    public static class AnswerPayload {
        private Long questionId;
        private Object content;
        private Boolean marked;
        private Integer durationSec;

        public Long getQuestionId() {
            return questionId;
        }

        public void setQuestionId(Long questionId) {
            this.questionId = questionId;
        }

        public Object getContent() {
            return content;
        }

        public void setContent(Object content) {
            this.content = content;
        }

        public Boolean getMarked() {
            return marked;
        }

        public void setMarked(Boolean marked) {
            this.marked = marked;
        }

        public Integer getDurationSec() {
            return durationSec;
        }

        public void setDurationSec(Integer durationSec) {
            this.durationSec = durationSec;
        }
    }

    // ------------------------------------------------------------------
    // 防作弊行为记录
    // ------------------------------------------------------------------

    /**
     * FR-03-03 防作弊控制：切屏检测并记录次数与时长、禁用右键与复制粘贴等。
     * 检测结果不直接判为作弊，而是形成异常行为记录供教师参考。
     */
    @Transactional
    public BehaviorLog reportBehavior(Long sessionId, String type, Map<String, Object> detail) {
        ExamSession session = lockOwnSession(sessionId);
        BehaviorLog bl = new BehaviorLog();
        bl.setSessionId(session.getId());
        bl.setType(type);
        bl.setDetail(detail == null ? null : JsonUtils.toJson(detail));
        bl.setOccurredAt(LocalDateTime.now());
        behaviorLogMapper.insert(bl);
        return bl;
    }

    public List<BehaviorLog> behaviors(Long sessionId) {
        return behaviorLogMapper.selectList(new LambdaQueryWrapper<BehaviorLog>()
                .eq(BehaviorLog::getSessionId, sessionId)
                .orderByAsc(BehaviorLog::getOccurredAt));
    }

    // ------------------------------------------------------------------
    // 会话读取与校验
    // ------------------------------------------------------------------

    public ExamSession requireSession(Long sessionId) {
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null) {
            throw BizException.notFound("作答会话不存在");
        }
        return session;
    }

    /** 学生只能访问本人作答会话；越权请求一律拒绝并记录（AC-14）。 */
    public ExamSession requireOwnSession(Long sessionId) {
        CurrentUser user = UserContext.require();
        ExamSession session = requireSession(sessionId);
        if (!Objects.equals(session.getStudentId(), user.getId())) {
            dataScopeService.assertSessionReadable(user, session.getStudentId(), sessionId);
            throw BizException.forbidden("无权访问他人作答会话");
        }
        return session;
    }

    /** 读取会话（含数据范围校验，供教师查看）。 */
    public ExamSession requireReadableSession(Long sessionId) {
        CurrentUser user = UserContext.require();
        ExamSession session = requireSession(sessionId);
        dataScopeService.assertSessionReadable(user, session.getStudentId(), sessionId);
        return session;
    }

    private ExamSession lockSession(Long id) {
        ExamSession session = examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getId, id).last("FOR UPDATE"));
        if (session == null) throw BizException.notFound("作答会话不存在");
        return session;
    }

    ExamSession lockOwnSession(Long id) {
        ExamSession session = lockSession(id);
        dataScopeService.assertSessionReadable(UserContext.require(), session.getStudentId(), id);
        return session;
    }

    private void assertAnswering(ExamSession session) {
        if (!LocalDateTime.now().isBefore(session.getDeadlineAt())) {
            throw BizException.conflict("作答时间已结束");
        }
        if (!"IN_PROGRESS".equals(session.getStatus())) {
            throw BizException.conflict("会话已交卷，无法继续作答");
        }
    }

    public Map<Long, List<String>> readOptionOrder(ExamSession session) {
        Map<String, List<String>> raw = JsonUtils.toObj(session.getOptionOrder(), Map.class);
        Map<Long, List<String>> result = new HashMap<>();
        if (raw == null) {
            return result;
        }
        for (Map.Entry<String, List<String>> e : raw.entrySet()) {
            try {
                result.put(Long.parseLong(e.getKey()), e.getValue());
            } catch (NumberFormatException ignored) {
                // 忽略非法键
            }
        }
        return result;
    }

    public List<Long> readQuestionOrder(ExamSession session) {
        List<Object> raw = JsonUtils.toObj(session.getQuestionOrder(), List.class);
        List<Long> result = new ArrayList<>();
        if (raw == null) {
            return result;
        }
        for (Object o : raw) {
            if (o instanceof Number n) {
                result.add(n.longValue());
            } else if (o != null) {
                try {
                    result.add(Long.parseLong(String.valueOf(o)));
                } catch (NumberFormatException ignored) {
                    // 忽略
                }
            }
        }
        return result;
    }

    private static List<String> toStringList(Object v) {
        List<String> out = new ArrayList<>();
        if (v instanceof java.util.Collection<?> c) {
            for (Object o : c) {
                if (o != null) {
                    out.add(String.valueOf(o));
                }
            }
        } else if (v != null) {
            out.add(String.valueOf(v));
        }
        return out;
    }

    // ------------------------------------------------------------------
    // 断线续答：恢复作答进度
    // ------------------------------------------------------------------

    static Object displayAnswer(List<String> order, Object original) {
        if (order == null || original == null) return original;
        if (original instanceof List<?> keys) {
            return keys.stream().map(key -> displayAnswer(order, key)).toList();
        }
        int index = order.indexOf(original);
        return index < 0 ? original : String.valueOf((char) ('A' + index));
    }

    /** 恢复作答进度：返回已保存的答案与标记，供断线后补传核对。 */
    public Map<String, Object> resumeState(Long sessionId) {
        ExamSession session = requireOwnSession(sessionId);
        var order = readOptionOrder(session);
        List<Answer> answers = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                .eq(Answer::getSessionId, sessionId));
        List<Map<String, Object>> items = new ArrayList<>();
        for (Answer a : answers) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("questionId", a.getQuestionId());
            m.put("content", displayAnswer(order.get(a.getQuestionId()), JsonUtils.toAny(a.getContent())));
            m.put("marked", a.getMarked());
            m.put("answeredAt", a.getAnsweredAt());
            m.put("durationSec", a.getDurationSec());
            items.add(m);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sessionId", session.getId());
        result.put("status", session.getStatus());
        result.put("startedAt", session.getStartedAt());
        result.put("deadlineAt", session.getDeadlineAt());
        result.put("remainingSeconds", Math.max(0,
                (Duration.between(LocalDateTime.now(), session.getDeadlineAt()).toMillis() + 999) / 1000));
        result.put("offlineSeconds", session.getOfflineSeconds());
        result.put("answers", items);
        return result;
    }

    public List<Map<String, Object>> scoreDetails(Long sessionId) {
        ExamSession session = requireOwnSession(sessionId);
        if (visibleTotalScore(session) == null) throw BizException.conflict("成绩尚未发布");
        var scores = gradingService.gradingsOfSession(sessionId).stream()
                .collect(Collectors.toMap(g -> g.getQuestionId(), g -> g));
        var order = readQuestionOrder(session);
        List<Map<String, Object>> items = new ArrayList<>();
        for (var q : examService.snapshotQuestions(session.getExamId())) {
            var g = scores.get(q.getQuestionId());
            if (g == null) continue;
            items.add(Map.of("questionId", q.getQuestionId(), "seq", order.indexOf(q.getQuestionId()) + 1,
                    "stem", q.getStem(), "fullScore", q.getScore(), "score", g.getFinalScore(),
                    "comment", Objects.toString(g.getComment(), "")));
        }
        items.sort(java.util.Comparator.comparingInt(m -> (int) m.get("seq")));
        return items;
    }

    /** 考试会话总分（仅成绩发布后对学生可见）。 */
    public BigDecimal visibleTotalScore(ExamSession session) {
        Exam exam = examService.requireExam(session.getExamId());
        if (!Boolean.TRUE.equals(exam.getScorePublished())) {
            return null;
        }
        return session.getTotalScore();
    }

    /** 查询学生在某考试下的会话。 */
    public ExamSession findSession(Long examId, Long studentId) {
        return examSessionMapper.selectOne(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .eq(ExamSession::getStudentId, studentId)
                .last("LIMIT 1"));
    }

    public List<ExamSession> sessionsOfExam(Long examId) {
        return examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId));
    }

    public Set<Long> sessionIdsOfExam(Long examId) {
        return sessionsOfExam(examId).stream().map(ExamSession::getId).collect(Collectors.toSet());
    }

    public List<Answer> answersOfSession(Long sessionId) {
        return answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                .eq(Answer::getSessionId, sessionId));
    }

    /** 到时自动交卷：倒计时归零自动交卷，未答题按零分计，记录自动交卷标记（AC-08）。 */
    public int autoSubmitExpired() {
        LocalDateTime now = LocalDateTime.now();
        List<ExamSession> expired = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getStatus, "IN_PROGRESS")
                .lt(ExamSession::getDeadlineAt, now));
        int count = 0;
        for (ExamSession session : expired) {
            try {
                Boolean submitted = transactions.execute(tx -> {
                    ExamSession current = lockSession(session.getId());
                    if (!"IN_PROGRESS".equals(current.getStatus())) return false;
                    submitInternalWithoutOwnerCheck(current, "AUTO");
                    return true;
                });
                if (Boolean.TRUE.equals(submitted)) count++;
            } catch (Exception e) {
                log.error("自动交卷失败 sessionId={}", session.getId(), e);
            }
        }
        return count;
    }

    /** 供自动交卷与补交使用：跳过所有者校验。 */
    @Transactional
    public void submitInternalWithoutOwnerCheck(ExamSession session, String submitType) {
        if (!"IN_PROGRESS".equals(session.getStatus())) {
            return;
        }
        session.setSubmittedAt(LocalDateTime.now());
        session.setSubmitType(submitType);
        session.setStatus("SUBMITTED");
        examSessionMapper.updateById(session);

        statusLogService.log("SESSION", session.getId(), FlowStatus.IN_PROGRESS.name(),
                FlowStatus.GRADING.name(), "交卷: " + submitType);
        auditService.record("SESSION_SUBMIT", "SESSION", session.getId(),
                Map.of("submitType", submitType));

        gradingService.autoGradeSession(session.getId());
        Exam exam = examService.requireExam(session.getExamId());
        if ("IN_PROGRESS".equals(exam.getStatus())) {
            examService.updateStatus(exam.getId(), FlowStatus.GRADING.name(), "到时自动交卷");
        }
    }

    /** 考试结束后把会话标记为已过期（用于统计）。 */
    public long countSubmitted(Long examId) {
        return examSessionMapper.selectCount(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId)
                .ne(ExamSession::getStatus, "IN_PROGRESS"));
    }
}
