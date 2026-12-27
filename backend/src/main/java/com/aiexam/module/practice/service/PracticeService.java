package com.aiexam.module.practice.service;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.MasteryLevel;
import com.aiexam.common.enums.PracticeLayer;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.module.diagnosis.entity.Diagnosis;
import com.aiexam.module.diagnosis.service.DiagnosisService;
import com.aiexam.module.grading.engine.GradingEngine;
import com.aiexam.module.grading.service.GradingService;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.kp.service.KnowledgePointService;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.practice.entity.Practice;
import com.aiexam.module.practice.entity.PracticeAnswer;
import com.aiexam.module.practice.entity.PracticeQuestion;
import com.aiexam.module.practice.mapper.PracticeAnswerMapper;
import com.aiexam.module.practice.mapper.PracticeMapper;
import com.aiexam.module.practice.mapper.PracticeQuestionMapper;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.module.question.entity.Question;
import com.aiexam.module.question.entity.QuestionKp;
import com.aiexam.module.question.mapper.QuestionKpMapper;
import com.aiexam.module.question.mapper.QuestionMapper;
import com.aiexam.module.question.service.QuestionService;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 练习模块服务（FR-05-04 分层练习推荐、FR-06-02 错题重练）。
 *
 * 分层由系统建议、教师确认，不强制自动下发，避免标签化；
 * 系统不自动向学生展示分层标签。
 */
@Service
public class PracticeService {

    /** 错题重练题量默认五至十道。 */
    private static final int RETRY_MIN = 5;
    private static final int RETRY_MAX = 10;
    private static final int RETRY_DEFAULT = 5;

    private final PracticeMapper practiceMapper;
    private final PracticeQuestionMapper practiceQuestionMapper;
    private final PracticeAnswerMapper practiceAnswerMapper;
    private final QuestionMapper questionMapper;
    private final QuestionKpMapper questionKpMapper;
    private final QuestionService questionService;
    private final KnowledgePointMapper knowledgePointMapper;
    private final KnowledgePointService knowledgePointService;
    private final DiagnosisService diagnosisService;
    private final GradingService gradingService;
    private final DataScopeService dataScopeService;
    private final AuditService auditService;

    public PracticeService(PracticeMapper practiceMapper,
                           PracticeQuestionMapper practiceQuestionMapper,
                           PracticeAnswerMapper practiceAnswerMapper,
                           QuestionMapper questionMapper,
                           QuestionKpMapper questionKpMapper,
                           QuestionService questionService,
                           KnowledgePointMapper knowledgePointMapper,
                           KnowledgePointService knowledgePointService,
                           DiagnosisService diagnosisService,
                           GradingService gradingService,
                           DataScopeService dataScopeService,
                           AuditService auditService) {
        this.practiceMapper = practiceMapper;
        this.practiceQuestionMapper = practiceQuestionMapper;
        this.practiceAnswerMapper = practiceAnswerMapper;
        this.questionMapper = questionMapper;
        this.questionKpMapper = questionKpMapper;
        this.questionService = questionService;
        this.knowledgePointMapper = knowledgePointMapper;
        this.knowledgePointService = knowledgePointService;
        this.diagnosisService = diagnosisService;
        this.gradingService = gradingService;
        this.dataScopeService = dataScopeService;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------
    // 分层建议
    // ------------------------------------------------------------------

    /**
     * 按掌握度把学生分为三层：
     * 巩固层（薄弱与未掌握知识点较多，练基础题）、
     * 提升层（基本掌握为主，练中等题）、
     * 拓展层（已掌握为主，练较难题）。
     */
    public Map<String, Object> suggestLayer(Long studentId, Long examId) {
        dataScopeService.assertStudentReadable(UserContext.require(), studentId);
        List<Diagnosis> list = examId == null
                ? diagnosisService.latestDiagnoses(studentId)
                : diagnosisService.diagnosesOf(examId, studentId);
        if (list.isEmpty()) {
            throw BizException.conflict("该学生暂无诊断数据，无法生成分层建议");
        }

        Map<String, Integer> dist = new LinkedHashMap<>();
        for (MasteryLevel level : MasteryLevel.values()) {
            dist.put(level.name(), 0);
        }
        for (Diagnosis d : list) {
            dist.merge(d.getLevel(), 1, Integer::sum);
        }
        int total = list.size();
        int weakCount = dist.getOrDefault(MasteryLevel.WEAK.name(), 0)
                + dist.getOrDefault(MasteryLevel.NOT_MASTERED.name(), 0);
        int basicCount = dist.getOrDefault(MasteryLevel.BASIC.name(), 0);
        int masteredCount = dist.getOrDefault(MasteryLevel.MASTERED.name(), 0);

        PracticeLayer layer;
        double weakRatio = total == 0 ? 0 : (double) weakCount / total;
        double basicRatio = total == 0 ? 0 : (double) basicCount / total;
        double masteredRatio = total == 0 ? 0 : (double) masteredCount / total;

        if (weakRatio >= 0.4) {
            layer = PracticeLayer.CONSOLIDATE;
        } else if (masteredRatio >= 0.5) {
            layer = PracticeLayer.EXTEND;
        } else if (basicRatio >= 0.4) {
            layer = PracticeLayer.IMPROVE;
        } else {
            layer = weakRatio > masteredRatio ? PracticeLayer.CONSOLIDATE : PracticeLayer.IMPROVE;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("studentId", studentId);
        result.put("examId", examId);
        result.put("suggestedLayer", layer.name());
        result.put("suggestedLayerLabel", layer.getLabel());
        result.put("targetDifficulty", layer.getTargetDifficulty());
        result.put("masteryDistribution", dist);
        result.put("knowledgePointCount", total);
        result.put("weakRatio", BigDecimal.valueOf(weakRatio).setScale(4, RoundingMode.HALF_UP));
        result.put("basicRatio", BigDecimal.valueOf(basicRatio).setScale(4, RoundingMode.HALF_UP));
        result.put("masteredRatio", BigDecimal.valueOf(masteredRatio).setScale(4, RoundingMode.HALF_UP));
        result.put("note", "分层由系统建议、教师确认，不强制自动下发");
        return result;
    }

    /**
     * 表 6-2：POST /api/practice/generate 生成分层练习。
     * 生成后状态为系统建议，需教师确认后生效。
     */
    @Transactional
    public Map<String, Object> generateLayered(Long studentId, Long examId, String layerName, Integer count) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可生成分层练习");
        }
        dataScopeService.assertStudentReadable(user, studentId);

        Map<String, Object> suggestion = suggestLayer(studentId, examId);
        PracticeLayer layer = layerName == null || layerName.isBlank()
                ? PracticeLayer.valueOf((String) suggestion.get("suggestedLayer"))
                : PracticeLayer.valueOf(layerName);

        List<Diagnosis> diagnoses = examId == null
                ? diagnosisService.latestDiagnoses(studentId)
                : diagnosisService.diagnosesOf(examId, studentId);
        List<Long> targetKps = switch (layer) {
            case CONSOLIDATE -> diagnoses.stream()
                    .filter(d -> MasteryLevel.WEAK.name().equals(d.getLevel())
                            || MasteryLevel.NOT_MASTERED.name().equals(d.getLevel()))
                    .map(Diagnosis::getKpId).toList();
            case IMPROVE -> diagnoses.stream()
                    .filter(d -> MasteryLevel.BASIC.name().equals(d.getLevel()))
                    .map(Diagnosis::getKpId).toList();
            case EXTEND -> diagnoses.stream()
                    .filter(d -> MasteryLevel.MASTERED.name().equals(d.getLevel()))
                    .map(Diagnosis::getKpId).toList();
        };
        if (targetKps.isEmpty()) {
            targetKps = diagnoses.stream().map(Diagnosis::getKpId).toList();
        }

        int size = count == null || count <= 0 ? RETRY_DEFAULT : Math.min(count, 20);
        List<Question> picked = pickQuestions(studentId, targetKps, layer.getTargetDifficulty(),
                size, Collections.emptySet());
        if (picked.isEmpty()) {
            throw BizException.conflict("题库中没有可用于该分层的已发布题目");
        }

        Practice practice = new Practice();
        practice.setStudentId(studentId);
        practice.setExamId(examId);
        practice.setPracticeType("LAYERED");
        practice.setLayer(layer.name());
        practice.setStatus("SUGGESTED");
        practice.setCreatedBy(user.getId());
        practice.setCreatedAt(LocalDateTime.now());
        practice.setTotalScore(picked.size() * 2);
        practiceMapper.insert(practice);

        int seq = 1;
        for (Question q : picked) {
            PracticeQuestion pq = new PracticeQuestion();
            pq.setPracticeId(practice.getId());
            pq.setQuestionId(q.getId());
            pq.setSeq(seq++);
            pq.setScore(2);
            practiceQuestionMapper.insert(pq);
        }

        auditService.record("PRACTICE_GENERATE", "PRACTICE", practice.getId(),
                Map.of("type", "LAYERED", "layer", layer.name(), "studentId", studentId));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("practice", practice);
        result.put("suggestion", suggestion);
        result.put("questionCount", picked.size());
        return result;
    }

    /** 教师确认分层练习后生效。 */
    @Transactional
    public Practice confirm(Long practiceId) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可确认分层练习");
        }
        Practice p = practiceMapper.selectById(practiceId);
        if (p == null) {
            throw BizException.notFound("练习不存在");
        }
        dataScopeService.assertStudentReadable(user, p.getStudentId());
        p.setStatus("CONFIRMED");
        p.setConfirmedBy(user.getId());
        p.setConfirmedAt(LocalDateTime.now());
        practiceMapper.updateById(p);
        auditService.record("PRACTICE_CONFIRM", "PRACTICE", practiceId, Map.of("status", "CONFIRMED"));
        return p;
    }

    // ------------------------------------------------------------------
    // 错题重练
    // ------------------------------------------------------------------

    /**
     * FR-06-02 错题重练：按知识点或时间生成重练卷。
     * 题量默认五至十道，优先选择同知识点、同难度、未做过的题目；
     * 题量不足时回退到同章节其他知识点。
     */
    @Transactional
    public Map<String, Object> generateRetry(Long studentId, Long kpId, Integer count,
                                             LocalDateTime from, LocalDateTime to) {
        CurrentUser user = UserContext.require();
        if (!Objects.equals(user.getId(), studentId)) {
            dataScopeService.assertStudentReadable(user, studentId);
        }

        int size = count == null || count <= 0 ? RETRY_DEFAULT
                : Math.max(RETRY_MIN, Math.min(count, RETRY_MAX));

        // 目标知识点：指定知识点，或按时间范围从错题中提取
        List<Long> targetKps = new ArrayList<>();
        if (kpId != null) {
            targetKps.add(kpId);
        } else {
            List<com.aiexam.module.diagnosis.entity.WrongItem> wrongs =
                    diagnosisService.wrongItemsOf(studentId, null, true);
            Set<Long> kps = new HashSet<>();
            for (com.aiexam.module.diagnosis.entity.WrongItem w : wrongs) {
                if (from != null && w.getCreatedAt() != null && w.getCreatedAt().isBefore(from)) {
                    continue;
                }
                if (to != null && w.getCreatedAt() != null && w.getCreatedAt().isAfter(to)) {
                    continue;
                }
                kps.add(w.getKpId());
            }
            targetKps.addAll(kps);
        }
        if (targetKps.isEmpty()) {
            throw BizException.conflict("没有可用于重练的错题");
        }

        Set<Long> answered = diagnosisService.answeredQuestionIds(studentId);
        List<Question> picked = new ArrayList<>();

        // 第一轮：同知识点、未做过
        for (Long kp : targetKps) {
            if (picked.size() >= size) {
                break;
            }
            picked.addAll(pickQuestions(studentId, List.of(kp), null, size - picked.size(), answered));
        }
        // 第二轮：同知识点、已做过（题量仍不足时）
        if (picked.size() < size) {
            for (Long kp : targetKps) {
                if (picked.size() >= size) {
                    break;
                }
                picked.addAll(pickQuestions(studentId, List.of(kp), null, size - picked.size(),
                        Collections.emptySet()));
            }
        }
        // 第三轮：题量不足时回退到同章节其他知识点
        if (picked.size() < size) {
            Set<Long> chapterKps = new HashSet<>();
            for (Long kp : targetKps) {
                Long parent = knowledgePointService.parentChapterId(kp);
                if (parent != null) {
                    chapterKps.addAll(knowledgePointService.descendantIds(parent));
                }
            }
            chapterKps.removeAll(targetKps);
            if (!chapterKps.isEmpty()) {
                picked.addAll(pickQuestions(studentId, new ArrayList<>(chapterKps), null,
                        size - picked.size(), answered));
            }
        }

        // 去重
        Map<Long, Question> unique = new LinkedHashMap<>();
        for (Question q : picked) {
            unique.putIfAbsent(q.getId(), q);
        }
        List<Question> finalPicked = new ArrayList<>(unique.values());
        if (finalPicked.isEmpty()) {
            throw BizException.conflict("题库中没有可用于重练的题目");
        }

        Practice practice = new Practice();
        practice.setStudentId(studentId);
        practice.setPracticeType("RETRY");
        practice.setKpId(kpId);
        practice.setStatus("CONFIRMED");
        practice.setCreatedBy(user.getId());
        practice.setCreatedAt(LocalDateTime.now());
        practice.setTotalScore(finalPicked.size() * 2);
        practiceMapper.insert(practice);

        int seq = 1;
        for (Question q : finalPicked) {
            PracticeQuestion pq = new PracticeQuestion();
            pq.setPracticeId(practice.getId());
            pq.setQuestionId(q.getId());
            pq.setSeq(seq++);
            pq.setScore(2);
            practiceQuestionMapper.insert(pq);
        }

        auditService.record("PRACTICE_GENERATE", "PRACTICE", practice.getId(),
                Map.of("type", "RETRY", "studentId", studentId, "questionCount", finalPicked.size()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("practice", practice);
        result.put("questionCount", finalPicked.size());
        result.put("fallbackUsed", finalPicked.size() < size);
        return result;
    }

    /**
     * 按知识点与难度选题，优先选择使用次数少、区分度高的题目。
     * excludeAnswered 为 true 时排除学生已做过的题目。
     */
    private List<Question> pickQuestions(Long studentId, List<Long> kpIds, Integer difficulty,
                                         int limit, Set<Long> excludeAnswered) {
        if (limit <= 0 || kpIds == null || kpIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> qIds = questionKpMapper.selectList(new LambdaQueryWrapper<QuestionKp>()
                        .in(QuestionKp::getKpId, kpIds))
                .stream().map(QuestionKp::getQuestionId).distinct().toList();
        if (qIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<Question> qw = new LambdaQueryWrapper<Question>()
                .in(Question::getId, qIds)
                .eq(Question::getStatus, "PUBLISHED");
        if (difficulty != null) {
            qw.eq(Question::getDifficulty, difficulty);
        }
        if (excludeAnswered != null && !excludeAnswered.isEmpty()) {
            qw.notIn(Question::getId, excludeAnswered);
        }
        List<Question> candidates = questionMapper.selectList(qw);
        candidates.sort(Comparator
                .comparingInt((Question q) -> q.getUsageCount() == null ? 0 : q.getUsageCount())
                .thenComparing(Comparator.comparing(
                        (Question q) -> q.getDiscrimination() == null
                                ? BigDecimal.ZERO : q.getDiscrimination()).reversed())
                .thenComparing(Question::getId));
        return candidates.size() > limit ? candidates.subList(0, limit) : candidates;
    }

    // ------------------------------------------------------------------
    // 查询与作答
    // ------------------------------------------------------------------

    public List<Practice> list(Long studentId, String practiceType) {
        CurrentUser user = UserContext.require();
        if (user.isStudent()) {
            studentId = user.getId();
        } else {
            dataScopeService.assertStudentReadable(user, studentId);
        }
        LambdaQueryWrapper<Practice> qw = new LambdaQueryWrapper<Practice>()
                .eq(Practice::getStudentId, studentId);
        if (practiceType != null && !practiceType.isBlank()) {
            qw.eq(Practice::getPracticeType, practiceType);
        }
        qw.orderByDesc(Practice::getId);
        if (user.isStudent()) qw.eq(Practice::getStatus, "CONFIRMED");
        List<Practice> results = practiceMapper.selectList(qw);
        if (user.isStudent()) results.forEach(p -> p.setLayer(null));
        return results;
    }

    /** 练习详情。系统不自动向学生展示分层标签：学生端不返回 layer 字段。 */
    public Map<String, Object> detail(Long practiceId) {
        Practice p = practiceMapper.selectById(practiceId);
        if (p == null) {
            throw BizException.notFound("练习不存在");
        }
        CurrentUser user = UserContext.require();
        if (user.isStudent()) {
            if (!"CONFIRMED".equals(p.getStatus())) throw BizException.forbidden("练习尚未下发");
            if (!Objects.equals(p.getStudentId(), user.getId())) {
                throw BizException.forbidden("无权访问他人练习");
            }
        } else {
            dataScopeService.assertStudentReadable(user, p.getStudentId());
        }

        List<PracticeQuestion> pqs = practiceQuestionMapper.selectList(
                new LambdaQueryWrapper<PracticeQuestion>()
                        .eq(PracticeQuestion::getPracticeId, practiceId)
                        .orderByAsc(PracticeQuestion::getSeq));
        List<Long> qIds = pqs.stream().map(PracticeQuestion::getQuestionId).toList();
        Map<Long, Question> qMap = qIds.isEmpty() ? Collections.emptyMap()
                : questionMapper.selectBatchIds(qIds).stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        Map<Long, PracticeAnswer> aMap = practiceAnswerMapper.selectList(
                        new LambdaQueryWrapper<PracticeAnswer>()
                                .eq(PracticeAnswer::getPracticeId, practiceId))
                .stream().collect(Collectors.toMap(PracticeAnswer::getQuestionId, a -> a));

        List<Map<String, Object>> items = new ArrayList<>();
        for (PracticeQuestion pq : pqs) {
            Question q = qMap.get(pq.getQuestionId());
            if (q == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("questionId", q.getId());
            item.put("seq", pq.getSeq());
            item.put("score", pq.getScore());
            item.put("type", q.getType());
            item.put("typeLabel", QuestionType.of(q.getType()).getLabel());
            item.put("stem", q.getStem());
            item.put("options", JsonUtils.toList(q.getOptions(), QuestionSaveRequest.Option.class));
            item.put("difficulty", q.getDifficulty());
            PracticeAnswer a = aMap.get(q.getId());
            item.put("answered", a != null);
            item.put("myAnswer", a == null ? null : JsonUtils.toAny(a.getContent()));
            item.put("myScore", a == null ? null : a.getScore());
            item.put("standardAnswer", a == null ? null : JsonUtils.toAny(q.getAnswer()));
            item.put("analysis", a == null ? null : q.getAnalysis());
            items.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", p.getId());
        result.put("studentId", p.getStudentId());
        result.put("practiceType", p.getPracticeType());
        result.put("status", p.getStatus());
        result.put("totalScore", p.getTotalScore());
        result.put("createdAt", p.getCreatedAt());
        // 分层标签仅对教师可见，避免标签化
        if (!user.isStudent()) {
            result.put("layer", p.getLayer());
            result.put("kpId", p.getKpId());
            result.put("confirmedBy", p.getConfirmedBy());
            result.put("confirmedAt", p.getConfirmedAt());
        }
        result.put("questions", items);
        return result;
    }

    /** 练习作答：客观题自动判分。 */
    @Transactional
    public Map<String, Object> submitAnswers(Long practiceId, Map<Long, Object> answers) {
        Practice p = practiceMapper.selectById(practiceId);
        if (p == null) {
            throw BizException.notFound("练习不存在");
        }
        CurrentUser user = UserContext.require();
        if (!Objects.equals(p.getStudentId(), user.getId())) {
            throw BizException.forbidden("只能作答本人的练习");
        }
        if (!"CONFIRMED".equals(p.getStatus())) throw BizException.conflict("练习尚未下发");

        List<PracticeQuestion> pqs = practiceQuestionMapper.selectList(
                new LambdaQueryWrapper<PracticeQuestion>()
                        .eq(PracticeQuestion::getPracticeId, practiceId));
        BigDecimal total = BigDecimal.ZERO;
        int graded = 0;

        for (PracticeQuestion pq : pqs) {
            Object content = answers == null ? null : answers.get(pq.getQuestionId());
            Question q = questionMapper.selectById(pq.getQuestionId());
            if (q == null) {
                continue;
            }
            PracticeAnswer existing = practiceAnswerMapper.selectOne(
                    new LambdaQueryWrapper<PracticeAnswer>()
                            .eq(PracticeAnswer::getPracticeId, practiceId)
                            .eq(PracticeAnswer::getQuestionId, pq.getQuestionId())
                            .last("LIMIT 1"));
            PracticeAnswer a = existing == null ? new PracticeAnswer() : existing;
            a.setPracticeId(practiceId);
            a.setQuestionId(pq.getQuestionId());
            a.setContent(content == null ? null : JsonUtils.toJson(content));
            a.setAnsweredAt(LocalDateTime.now());

            BigDecimal score = null;
            if (QuestionType.of(q.getType()).isObjective()) {
                Map<String, String> rules = gradingService.effectiveRules(q.getType(),
                        q.getGradingRuleOverride());
                GradingEngine.Outcome outcome = GradingEngine.grade(q.getType(), q.getAnswer(),
                        a.getContent(), BigDecimal.valueOf(pq.getScore()), rules);
                score = outcome.score;
                total = total.add(score);
                graded++;
            }
            a.setScore(score);
            if (a.getId() == null) {
                practiceAnswerMapper.insert(a);
            } else {
                practiceAnswerMapper.updateById(a);
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("practiceId", practiceId);
        result.put("objectiveScore", total.setScale(2, RoundingMode.HALF_UP));
        result.put("gradedCount", graded);
        result.put("note", "主观题需教师评阅");
        return result;
    }
}
