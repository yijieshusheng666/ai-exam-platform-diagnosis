package com.aiexam.module.grading.service;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.module.exam.entity.Answer;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.entity.ExamSession;
import com.aiexam.module.exam.entity.ExamSnapshotAnswer;
import com.aiexam.module.exam.entity.ExamSnapshotQuestion;
import com.aiexam.module.exam.mapper.AnswerMapper;
import com.aiexam.module.exam.mapper.ExamSessionMapper;
import com.aiexam.module.exam.service.ExamService;
import com.aiexam.module.grading.engine.GradingEngine;
import com.aiexam.module.grading.entity.Grading;
import com.aiexam.module.grading.entity.GradingRule;
import com.aiexam.module.grading.mapper.GradingMapper;
import com.aiexam.module.grading.mapper.GradingRuleMapper;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.org.service.StatusLogService;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.model.ModelGateway;
import com.aiexam.model.ModelSchemaValidator;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import java.util.stream.Collectors;

/**
 * 阅卷模块服务（FR-04-01 客观题自动判分、FR-04-02 主观题辅助评分、FR-04-03 人工阅卷）。
 *
 * 主观题采用「机器建议 + 人工确认」模式：模型建议不被直接采用，
 * 未经教师确认的分数不对外发布。
 */
@Service
public class GradingService {

    private static final Logger log = LoggerFactory.getLogger(GradingService.class);

    private final GradingMapper gradingMapper;
    private final GradingRuleMapper gradingRuleMapper;
    private final ExamSessionMapper examSessionMapper;
    private final AnswerMapper answerMapper;
    private final ExamService examService;
    private final SysUserMapper sysUserMapper;
    private final DataScopeService dataScopeService;
    private final AuditService auditService;
    private final StatusLogService statusLogService;
    private final ModelGateway modelGateway;

    public GradingService(GradingMapper gradingMapper,
                          GradingRuleMapper gradingRuleMapper,
                          ExamSessionMapper examSessionMapper,
                          AnswerMapper answerMapper,
                          ExamService examService,
                          SysUserMapper sysUserMapper,
                          DataScopeService dataScopeService,
                          AuditService auditService,
                          StatusLogService statusLogService,
                          ModelGateway modelGateway) {
        this.gradingMapper = gradingMapper;
        this.gradingRuleMapper = gradingRuleMapper;
        this.examSessionMapper = examSessionMapper;
        this.answerMapper = answerMapper;
        this.examService = examService;
        this.sysUserMapper = sysUserMapper;
        this.dataScopeService = dataScopeService;
        this.auditService = auditService;
        this.statusLogService = statusLogService;
        this.modelGateway = modelGateway;
    }

    // ------------------------------------------------------------------
    // 判分规则
    // ------------------------------------------------------------------

    /** 读取某题型的生效判分规则（数据库配置 + 单题覆盖）。 */
    public Map<String, String> effectiveRules(String questionType, String overrideJson) {
        Map<String, String> rules = new LinkedHashMap<>();
        List<GradingRule> dbRules = gradingRuleMapper.selectList(
                new LambdaQueryWrapper<GradingRule>().eq(GradingRule::getQuestionType, questionType));
        for (GradingRule r : dbRules) {
            rules.put(r.getRuleKey(), r.getRuleValue());
        }
        if (overrideJson != null && !overrideJson.isBlank()) {
            Map<String, Object> override = JsonUtils.toObj(overrideJson, Map.class);
            if (override != null) {
                for (Map.Entry<String, Object> e : override.entrySet()) {
                    rules.put(e.getKey(), String.valueOf(e.getValue()));
                }
            }
        }
        return rules;
    }

    // ------------------------------------------------------------------
    // 自动判分
    // ------------------------------------------------------------------

    /**
     * 交卷后即时判客观题，并为全部题目建立评分记录。
     * 未答题目按零分计。主观题生成模型建议分并置为待人工确认。
     */
    @Transactional
    public void autoGradeSession(Long sessionId) {
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null) {
            return;
        }
        List<ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(session.getExamId());
        Map<Long, ExamSnapshotAnswer> stdMap = examService.snapshotAnswers(session.getExamId());
        Map<Long, Answer> answerMap = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                        .eq(Answer::getSessionId, sessionId))
                .stream().collect(Collectors.toMap(Answer::getQuestionId, a -> a));

        for (ExamSnapshotQuestion sq : snapshot) {
            Grading existing = gradingMapper.selectOne(new LambdaQueryWrapper<Grading>()
                    .eq(Grading::getSessionId, sessionId)
                    .eq(Grading::getQuestionId, sq.getQuestionId())
                    .last("LIMIT 1"));
            if (existing != null && existing.getFinalScore() != null) {
                // 已由教师确认的分数不覆盖
                continue;
            }
            gradeOne(sessionId, sq, stdMap.get(sq.getQuestionId()),
                    answerMap.get(sq.getQuestionId()), existing);
        }

        recomputeSessionTotal(sessionId);
        maybeMarkSessionGraded(sessionId);
    }

    /**
     * 补交补录后对指定题目重新判分（AC-21：补录后成绩更新且留痕）。
     * 与 autoGradeSession 不同，这里不跳过已有最终分的题目，因为答案已被补录。
     */
    @Transactional
    public void regradeQuestions(Long sessionId, java.util.Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return;
        }
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null) {
            return;
        }
        Map<Long, ExamSnapshotAnswer> stdMap = examService.snapshotAnswers(session.getExamId());
        Map<Long, Answer> answerMap = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                        .eq(Answer::getSessionId, sessionId))
                .stream().collect(Collectors.toMap(Answer::getQuestionId, a -> a));

        for (ExamSnapshotQuestion sq : examService.snapshotQuestions(session.getExamId())) {
            if (!questionIds.contains(sq.getQuestionId())) {
                continue;
            }
            Grading existing = gradingMapper.selectOne(new LambdaQueryWrapper<Grading>()
                    .eq(Grading::getSessionId, sessionId)
                    .eq(Grading::getQuestionId, sq.getQuestionId())
                    .last("LIMIT 1"));
            gradeOne(sessionId, sq, stdMap.get(sq.getQuestionId()),
                    answerMap.get(sq.getQuestionId()), existing);
        }
        recomputeSessionTotal(sessionId);
        maybeMarkSessionGraded(sessionId);
    }

    /** 单题判分：客观题按规则判分，主观题生成模型建议并待人工确认。 */
    private void gradeOne(Long sessionId, ExamSnapshotQuestion sq, ExamSnapshotAnswer std,
                          Answer ans, Grading existing) {
        String studentJson = ans == null ? null : ans.getContent();
        BigDecimal fullScore = BigDecimal.valueOf(sq.getScore());

        Grading g = existing == null ? new Grading() : existing;
        g.setSessionId(sessionId);
        g.setQuestionId(sq.getQuestionId());
        g.setGraderId(null);
        g.setGradedAt(null);
        g.setComment(null);

        QuestionType type = QuestionType.of(sq.getType());
        Map<String, String> rules = effectiveRules(sq.getType(),
                std == null ? null : std.getGradingRuleOverride());

        if (type.isObjective()) {
            GradingEngine.Outcome outcome = GradingEngine.grade(
                    sq.getType(), std == null ? null : std.getAnswer(),
                    studentJson, fullScore, rules);
            g.setAutoScore(outcome.score);
            g.setAiStatus("NOT_APPLICABLE");
            if (outcome.needsManual) {
                // 填空匹配失败进入人工复核队列
                g.setNeedsManual(true);
                g.setFinalScore(null);
            } else {
                g.setNeedsManual(false);
                g.setFinalScore(outcome.score);
                g.setGradedAt(LocalDateTime.now());
            }
        } else {
            // 主观题：机器建议 + 人工确认
            g.setAutoScore(null);
            boolean answered = studentJson != null && !asText(studentJson).isBlank()
                    && !"null".equals(studentJson);
            if (!answered) {
                // 未答题目按零分计，无需进入人工队列
                g.setNeedsManual(false);
                g.setFinalScore(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
                g.setAiStatus("NOT_APPLICABLE");
                g.setGradedAt(LocalDateTime.now());
            } else {
                g.setNeedsManual(true);
                g.setFinalScore(null);
                applyAiSuggestion(g, sq, std, studentJson, fullScore);
            }
        }

        if (g.getId() == null) {
            gradingMapper.insert(g);
        } else {
            gradingMapper.updateById(g);
        }
    }

    /** 生成主观题模型建议分与要点比对表。 */
    private void applyAiSuggestion(Grading g, ExamSnapshotQuestion sq, ExamSnapshotAnswer std,
                                   String studentJson, BigDecimal fullScore) {
        if (!modelGateway.available()) {
            g.setAiStatus("SKIPPED");
            g.setAiScore(null);
            g.setAiDetail(null);
            return;
        }
        ModelGateway.ScoringInput input = new ModelGateway.ScoringInput();
        input.stem = sq.getStem();
        input.standardAnswer = std == null ? null : asText(std.getAnswer());
        input.studentAnswer = asText(studentJson);
        List<QuestionSaveRequest.ScoringPoint> points = std == null
                ? Collections.emptyList()
                : JsonUtils.toList(std.getScoringPoints(), QuestionSaveRequest.ScoringPoint.class);
        for (QuestionSaveRequest.ScoringPoint p : points) {
            input.scoringPoints.add(new ModelGateway.ScoringInput.Point(p.getPoint(),
                    p.getScore() == null ? 0 : p.getScore()));
        }

        ModelGateway.ScoringSuggestion suggestion = modelGateway.suggestScore(input);
        if (suggestion == null || !suggestion.schemaValid) {
            // 校验失败则该题转为纯人工评分，并标注「辅助评分未完成」
            g.setAiStatus("FAILED");
            g.setAiScore(null);
            g.setAiDetail(null);
            return;
        }
        double max = input.scoringPoints.stream().mapToInt(p -> p.score).sum();
        double capped = Math.max(0, Math.min(suggestion.totalSuggestScore, Math.min(max, fullScore.doubleValue())));
        g.setAiStatus("SUCCEEDED");
        g.setAiScore(BigDecimal.valueOf(capped).setScale(2, RoundingMode.HALF_UP));
        g.setAiDetail(JsonUtils.toJson(ModelSchemaValidator.PointHitView.from(suggestion)));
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
    // 阅卷队列
    // ------------------------------------------------------------------

    /**
     * 表 6-2：GET /api/exams/{id}/grading-queue 获取待阅卷列表。
     * 支持按题阅卷与按人阅卷两种模式。
     */
    public Map<String, Object> gradingQueue(Long examId, String mode, Long questionId, Long studentId) {
        CurrentUser user = UserContext.require();
        Exam exam = examService.requireReadable(examId);

        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId));
        // 教师只能访问所授班级数据
        List<ExamSession> scoped = sessions.stream().filter(s -> {
            if (user.isAdminSide() || user.isResearchLeader()) {
                return true;
            }
            SysUser stu = sysUserMapper.selectById(s.getStudentId());
            return stu != null && dataScopeService.readableClassIds(user).contains(stu.getClassId());
        }).toList();

        List<Long> sessionIds = scoped.stream().map(ExamSession::getId).toList();
        if (sessionIds.isEmpty()) {
            return Map.of("mode", mode == null ? "BY_QUESTION" : mode, "items", Collections.emptyList(),
                    "examTitle", exam.getTitle(), "total", 0, "pendingCount", 0, "scorePublished", exam.getScorePublished());
        }

        LambdaQueryWrapper<Grading> qw = new LambdaQueryWrapper<Grading>()
                .in(Grading::getSessionId, sessionIds);
        if (questionId != null) {
            qw.eq(Grading::getQuestionId, questionId);
        }
        if (studentId != null) {
            List<Long> sids = scoped.stream().filter(s -> Objects.equals(s.getStudentId(), studentId))
                    .map(ExamSession::getId).toList();
            if (sids.isEmpty()) {
                return Map.of("mode", mode == null ? "BY_QUESTION" : mode, "items", Collections.emptyList(),
                    "examTitle", exam.getTitle(), "total", 0, "pendingCount", 0, "scorePublished", exam.getScorePublished());
            }
            qw.in(Grading::getSessionId, sids);
        }
        List<Grading> gradings = gradingMapper.selectList(qw);

        Map<Long, ExamSnapshotQuestion> snapshot = examService.snapshotQuestions(examId).stream()
                .collect(Collectors.toMap(ExamSnapshotQuestion::getQuestionId, s -> s));
        Map<Long, ExamSnapshotAnswer> stdMap = examService.snapshotAnswers(examId);
        Map<Long, ExamSession> sessionMap = scoped.stream()
                .collect(Collectors.toMap(ExamSession::getId, s -> s));
        Map<Long, String> studentNames = scoped.stream().map(ExamSession::getStudentId)
                .distinct().collect(Collectors.toList()).isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(scoped.stream().map(ExamSession::getStudentId)
                        .distinct().collect(Collectors.toList())).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getRealName));

        Map<String, Answer> answerMap = answerMapper.selectList(new LambdaQueryWrapper<Answer>()
                        .in(Answer::getSessionId, sessionIds))
                .stream().collect(Collectors.toMap(
                        a -> a.getSessionId() + ":" + a.getQuestionId(), a -> a, (a, b) -> a));

        List<Map<String, Object>> items = new ArrayList<>();
        for (Grading g : gradings) {
            ExamSnapshotQuestion sq = snapshot.get(g.getQuestionId());
            if (sq == null) {
                continue;
            }
            ExamSession session = sessionMap.get(g.getSessionId());
            Answer ans = answerMap.get(g.getSessionId() + ":" + g.getQuestionId());

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("gradingId", g.getId());
            item.put("sessionId", g.getSessionId());
            item.put("studentId", session == null ? null : session.getStudentId());
            item.put("studentName", session == null ? null : studentNames.get(session.getStudentId()));
            item.put("questionId", g.getQuestionId());
            item.put("seq", sq.getSeq());
            item.put("type", sq.getType());
            item.put("typeLabel", QuestionType.of(sq.getType()).getLabel());
            item.put("stem", sq.getStem());
            item.put("fullScore", sq.getScore());
            item.put("options", JsonUtils.toList(sq.getOptions(), QuestionSaveRequest.Option.class));
            item.put("standardAnswer", JsonUtils.toAny(
                    stdMap.get(g.getQuestionId()) == null ? null : stdMap.get(g.getQuestionId()).getAnswer()));
            item.put("scoringPoints", JsonUtils.toList(
                    stdMap.get(g.getQuestionId()) == null ? null : stdMap.get(g.getQuestionId()).getScoringPoints(),
                    QuestionSaveRequest.ScoringPoint.class));
            item.put("analysis", stdMap.get(g.getQuestionId()) == null ? null
                    : stdMap.get(g.getQuestionId()).getAnalysis());
            item.put("studentAnswer", ans == null ? null : JsonUtils.toAny(ans.getContent()));
            item.put("autoScore", g.getAutoScore());
            item.put("aiScore", g.getAiScore());
            item.put("aiStatus", g.getAiStatus());
            item.put("aiDetail", JsonUtils.toList(g.getAiDetail(), ModelSchemaValidator.PointHitView.class));
            item.put("finalScore", g.getFinalScore());
            item.put("comment", g.getComment());
            item.put("needsManual", g.getNeedsManual());
            item.put("gradedAt", g.getGradedAt());
            items.add(item);
        }

        if ("BY_STUDENT".equalsIgnoreCase(mode)) {
            items.sort((a, b) -> {
                int c = String.valueOf(a.get("studentName")).compareTo(String.valueOf(b.get("studentName")));
                return c != 0 ? c : Integer.compare(
                        ((Number) a.get("seq")).intValue(), ((Number) b.get("seq")).intValue());
            });
        } else {
            items.sort((a, b) -> {
                int c = Integer.compare(((Number) a.get("seq")).intValue(), ((Number) b.get("seq")).intValue());
                return c != 0 ? c : String.valueOf(a.get("studentName"))
                        .compareTo(String.valueOf(b.get("studentName")));
            });
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examId", exam.getId());
        result.put("examTitle", exam.getTitle());
        result.put("scorePublished", exam.getScorePublished());
        result.put("mode", mode == null ? "BY_QUESTION" : mode);
        result.put("total", items.size());
        result.put("pendingCount", items.stream()
                .filter(i -> i.get("finalScore") == null).count());
        result.put("items", items);
        return result;
    }

    // ------------------------------------------------------------------
    // 人工阅卷
    // ------------------------------------------------------------------

    /**
     * 表 6-2：PUT /api/gradings/{id} 提交评分。
     * 最终分以教师确认为准，模型建议分留痕（AC-11）。
     */
    @Transactional
    public Map<String, Object> submitGrading(Long gradingId, BigDecimal finalScore, String comment,
                                            List<Map<String, Object>> pointAdjustments) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可阅卷");
        }
        Grading g = gradingMapper.selectById(gradingId);
        if (g == null) {
            throw BizException.notFound("评分记录不存在");
        }
        ExamSession session = examSessionMapper.selectById(g.getSessionId());
        if (session == null) {
            throw BizException.notFound("作答会话不存在");
        }
        dataScopeService.assertSessionReadable(user, session.getStudentId(), session.getId());

        if (Boolean.TRUE.equals(examService.lockExam(session.getExamId()).getScorePublished())) {
            throw BizException.conflict("成绩已发布，请通过成绩复核更正");
        }
        ExamSnapshotQuestion sq = examService.snapshotQuestions(session.getExamId()).stream()
                .filter(s -> Objects.equals(s.getQuestionId(), g.getQuestionId()))
                .findFirst().orElse(null);
        int fullScore = sq == null ? Integer.MAX_VALUE : sq.getScore();

        if (finalScore == null) {
            throw new BizException("最终分不能为空");
        }
        if (finalScore.compareTo(BigDecimal.ZERO) < 0 || finalScore.compareTo(BigDecimal.valueOf(fullScore)) > 0) {
            throw new BizException("最终分需在 0 到 " + fullScore + " 之间");
        }

        BigDecimal before = g.getFinalScore();
        g.setFinalScore(finalScore.setScale(2, RoundingMode.HALF_UP));
        if (comment != null) {
            g.setComment(comment);
        }
        // 保留模型原始要点与建议分，教师修正单独进入审计。
        g.setNeedsManual(false);
        g.setGraderId(user.getId());
        g.setGradedAt(LocalDateTime.now());
        gradingMapper.updateById(g);

        auditService.record("GRADING_SUBMIT", "GRADING", gradingId,
                Map.of("questionId", g.getQuestionId(),
                        "pointAdjustments", pointAdjustments == null ? List.of() : pointAdjustments,
                        "before", before == null ? "" : before.toString(),
                        "after", g.getFinalScore().toString(),
                        "aiScore", g.getAiScore() == null ? "" : g.getAiScore().toString()));

        recomputeSessionTotal(session.getId());
        maybeMarkSessionGraded(session.getId());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("gradingId", g.getId());
        result.put("finalScore", g.getFinalScore());
        result.put("aiScore", g.getAiScore());
        result.put("graderId", g.getGraderId());
        result.put("gradedAt", g.getGradedAt());
        return result;
    }

    /** 全部题目评分完成后会话标记为已阅卷。 */
    private void maybeMarkSessionGraded(Long sessionId) {
        long pending = gradingMapper.selectCount(new LambdaQueryWrapper<Grading>()
                .eq(Grading::getSessionId, sessionId)
                .isNull(Grading::getFinalScore));
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session == null) {
            return;
        }
        String to = pending == 0 ? "GRADED" : "SUBMITTED";
        if (!Objects.equals(session.getStatus(), to)) {
            String from = session.getStatus();
            session.setStatus(to);
            examSessionMapper.updateById(session);
            statusLogService.log("SESSION", sessionId, from, to,
                    pending == 0 ? "全部题目评分完成" : "仍有 " + pending + " 题待评分");
        }
    }

    /** 重新计算会话总分。 */
    @Transactional
    public BigDecimal recomputeSessionTotal(Long sessionId) {
        List<Grading> gradings = gradingMapper.selectList(new LambdaQueryWrapper<Grading>()
                .eq(Grading::getSessionId, sessionId));
        BigDecimal total = BigDecimal.ZERO;
        for (Grading g : gradings) {
            if (g.getFinalScore() != null) {
                total = total.add(g.getFinalScore());
            }
        }
        total = total.setScale(2, RoundingMode.HALF_UP);
        ExamSession session = examSessionMapper.selectById(sessionId);
        if (session != null) {
            session.setTotalScore(total);
            examSessionMapper.updateById(session);
        }
        return total;
    }

    /** 预览成绩（教师确认发布前）。 */
    public Map<String, Object> scorePreview(Long examId) {
        examService.requireReadable(examId);
        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId));
        CurrentUser user = UserContext.require();
        if (user.isTeacher()) {
            var ids = dataScopeService.readableClassIds(user);
            var students = sysUserMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .in(SysUser::getClassId, ids)).stream().map(SysUser::getId).collect(Collectors.toSet());
            sessions = sessions.stream().filter(s -> students.contains(s.getStudentId())).toList();
        }
        Map<Long, String> names = sessions.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(sessions.stream().map(ExamSession::getStudentId)
                        .distinct().collect(Collectors.toList())).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getRealName));

        List<Map<String, Object>> rows = new ArrayList<>();
        long pendingTotal = 0;
        for (ExamSession s : sessions) {
            long pending = gradingMapper.selectCount(new LambdaQueryWrapper<Grading>()
                    .eq(Grading::getSessionId, s.getId())
                    .isNull(Grading::getFinalScore));
            pendingTotal += pending;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("sessionId", s.getId());
            row.put("studentId", s.getStudentId());
            row.put("studentName", names.get(s.getStudentId()));
            row.put("status", s.getStatus());
            row.put("submitType", s.getSubmitType());
            row.put("submittedAt", s.getSubmittedAt());
            row.put("totalScore", s.getTotalScore());
            row.put("pendingCount", pending);
            rows.add(row);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examId", examId);
        result.put("sessionCount", rows.size());
        result.put("pendingGradingCount", pendingTotal);
        result.put("rows", rows);
        return result;
    }

    /** 会话内评分明细（供成绩复核与错题归集使用）。 */
    public List<Grading> gradingsOfSession(Long sessionId) {
        return gradingMapper.selectList(new LambdaQueryWrapper<Grading>()
                .eq(Grading::getSessionId, sessionId));
    }

    public Grading findGrading(Long sessionId, Long questionId) {
        return gradingMapper.selectOne(new LambdaQueryWrapper<Grading>()
                .eq(Grading::getSessionId, sessionId)
                .eq(Grading::getQuestionId, questionId)
                .last("LIMIT 1"));
    }

    /** 是否仍有待评分题目。 */
    public long pendingCount(Long examId) {
        List<Long> sessionIds = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                        .eq(ExamSession::getExamId, examId))
                .stream().map(ExamSession::getId).toList();
        if (sessionIds.isEmpty()) {
            return 0;
        }
        return gradingMapper.selectCount(new LambdaQueryWrapper<Grading>()
                .in(Grading::getSessionId, sessionIds)
                .isNull(Grading::getFinalScore));
    }

    /** 成绩调整（复核通过后调用），保留原值与新值。 */
    @Transactional
    public void adjustScore(Long sessionId, Long questionId, BigDecimal newScore, Long operatorId) {
        Grading g = findGrading(sessionId, questionId);
        if (g == null) {
            throw BizException.notFound("评分记录不存在");
        }
        var session = examSessionMapper.selectById(sessionId);
        validateScore(session.getExamId(), questionId, newScore);
        BigDecimal old = g.getFinalScore();
        g.setFinalScore(newScore.setScale(2, RoundingMode.HALF_UP));
        g.setGraderId(operatorId);
        g.setGradedAt(LocalDateTime.now());
        gradingMapper.updateById(g);
        auditService.record("SCORE_ADJUST", "GRADING", g.getId(),
                Map.of("questionId", questionId,
                        "oldScore", old == null ? "" : old.toString(),
                        "newScore", newScore.toString()));
        recomputeSessionTotal(sessionId);
        maybeMarkSessionGraded(sessionId);
    }

    private void validateScore(Long examId, Long questionId, BigDecimal score) {
        int max = examService.snapshotQuestion(examId, questionId).getScore();
        if (score == null || score.signum() < 0 || score.compareTo(BigDecimal.valueOf(max)) > 0) {
            throw new BizException("分数必须在 0 到 " + max + " 之间");
        }
    }

    /** 题目被判定为错误或作废时的处理（异常流程：题目错误）。 */
    @Transactional
    public void scoreQuestionForAll(Long examId, Long questionId, String action, BigDecimal score) {
        examService.assertManageAll(examId);
        if (Boolean.TRUE.equals(examService.lockExam(examId).getScorePublished())) {
            throw BizException.conflict("成绩已发布，请通过成绩复核更正");
        }
        validateScore(examId, questionId, "VOID".equalsIgnoreCase(action) ? BigDecimal.ZERO : score);
        List<ExamSession> sessions = examSessionMapper.selectList(new LambdaQueryWrapper<ExamSession>()
                .eq(ExamSession::getExamId, examId));
        for (ExamSession s : sessions) {
            Grading g = findGrading(s.getId(), questionId);
            if (g == null) {
                continue;
            }
            if ("VOID".equalsIgnoreCase(action)) {
                // 作废：该题不计分
                g.setFinalScore(BigDecimal.ZERO);
                g.setComment("题目作废，不计分");
            } else {
                // 全员计分
                g.setFinalScore(score == null ? BigDecimal.ZERO : score);
                g.setComment("题目错误，全员计分");
            }
            g.setNeedsManual(false);
            g.setGradedAt(LocalDateTime.now());
            gradingMapper.updateById(g);
            recomputeSessionTotal(s.getId());
            maybeMarkSessionGraded(s.getId());
        }
        auditService.record("QUESTION_ERROR_HANDLE", "EXAM", examId,
                Map.of("questionId", questionId, "action", action));
    }
}
