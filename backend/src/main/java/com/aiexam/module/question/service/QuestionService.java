package com.aiexam.module.question.service;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.Difficulty;
import com.aiexam.common.enums.QuestionStatus;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.common.enums.Role;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.org.service.StatusLogService;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.module.question.dto.QuestionVO;
import com.aiexam.module.question.entity.Question;
import com.aiexam.module.question.entity.QuestionKp;
import com.aiexam.module.question.mapper.QuestionKpMapper;
import com.aiexam.module.question.mapper.QuestionMapper;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 题库模块服务（FR-01-02 题目录入、FR-01-03 题目属性标注、FR-01-05 题目审核）。
 */
@Service
public class QuestionService {

    private final QuestionMapper questionMapper;
    private final QuestionKpMapper questionKpMapper;
    private final KnowledgePointMapper knowledgePointMapper;
    private final SysUserMapper sysUserMapper;
    private final AuditService auditService;
    private final StatusLogService statusLogService;

    public QuestionService(QuestionMapper questionMapper,
                           QuestionKpMapper questionKpMapper,
                           KnowledgePointMapper knowledgePointMapper,
                           SysUserMapper sysUserMapper,
                           AuditService auditService,
                           StatusLogService statusLogService) {
        this.questionMapper = questionMapper;
        this.questionKpMapper = questionKpMapper;
        this.knowledgePointMapper = knowledgePointMapper;
        this.sysUserMapper = sysUserMapper;
        this.auditService = auditService;
        this.statusLogService = statusLogService;
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public Page<QuestionVO> page(int pageNo, int pageSize, String type, Integer difficulty,
                                 String status, Long kpId, Long creatorId, String keyword) {
        LambdaQueryWrapper<Question> qw = new LambdaQueryWrapper<>();
        if (type != null && !type.isBlank()) {
            qw.eq(Question::getType, type);
        }
        if (difficulty != null) {
            qw.eq(Question::getDifficulty, difficulty);
        }
        if (status != null && !status.isBlank()) {
            qw.eq(Question::getStatus, status);
        }
        if (creatorId != null) {
            qw.eq(Question::getCreatorId, creatorId);
        }
        if (keyword != null && !keyword.isBlank()) {
            qw.like(Question::getStem, keyword);
        }
        if (kpId != null) {
            List<Long> ids = questionKpMapper.selectList(
                            new LambdaQueryWrapper<QuestionKp>().eq(QuestionKp::getKpId, kpId))
                    .stream().map(QuestionKp::getQuestionId).distinct().collect(Collectors.toList());
            if (ids.isEmpty()) {
                return new Page<>(pageNo, pageSize, 0);
            }
            qw.in(Question::getId, ids);
        }
        qw.orderByDesc(Question::getId);

        Page<Question> page = questionMapper.selectPage(new Page<>(pageNo, pageSize), qw);
        List<QuestionVO> vos = toVoList(page.getRecords());
        Page<QuestionVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        result.setRecords(vos);
        return result;
    }

    public QuestionVO getVo(Long id) {
        return toVo(requireQuestion(id));
    }

    public Question requireQuestion(Long id) {
        Question q = questionMapper.selectById(id);
        if (q == null) {
            throw BizException.notFound("题目不存在");
        }
        return q;
    }

    // ------------------------------------------------------------------
    // 创建与修改
    // ------------------------------------------------------------------

    /** 表 6-2：POST /api/questions 创建题目。 */
    @Transactional
    public QuestionVO create(QuestionSaveRequest req) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可录入题目");
        }
        validate(req);

        Question q = new Question();
        applyRequest(q, req);
        q.setStatus(QuestionStatus.DRAFT.name());
        q.setCreatorId(user.getId());
        q.setUsageCount(0);
        q.setCreatedAt(LocalDateTime.now());
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.insert(q);

        saveKpRelations(q.getId(), req);

        statusLogService.log("QUESTION", q.getId(), null, QuestionStatus.DRAFT.name(), "题目录入");
        auditService.record("QUESTION_CREATE", "QUESTION", q.getId(),
                Map.of("type", q.getType(), "difficulty", q.getDifficulty()));
        return toVo(q);
    }

    /** 表 6-2：PUT /api/questions/{id} 修改题目（草稿态）。 */
    @Transactional
    public QuestionVO update(Long id, QuestionSaveRequest req) {
        CurrentUser user = UserContext.require();
        Question q = requireQuestion(id);
        assertEditable(user, q);

        validate(req);
        applyRequest(q, req);
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(q);

        questionKpMapper.delete(new LambdaQueryWrapper<QuestionKp>().eq(QuestionKp::getQuestionId, id));
        saveKpRelations(id, req);

        auditService.record("QUESTION_UPDATE", "QUESTION", id,
                Map.of("type", q.getType(), "status", q.getStatus()));
        return toVo(q);
    }

    /** 校验题目是否可编辑：草稿态且为创建者（教研组长可编辑本学科题目）。 */
    private void assertEditable(CurrentUser user, Question q) {
        if (!QuestionStatus.DRAFT.name().equals(q.getStatus())) {
            throw BizException.conflict("仅草稿态题目可修改，当前状态: " + q.getStatus());
        }
        boolean owner = Objects.equals(q.getCreatorId(), user.getId());
        if (!owner && !user.isResearchLeader()) {
            auditService.recordDenied("QUESTION_UPDATE_DENIED", "QUESTION", q.getId(),
                    Map.of("actor", user.getId()), null);
            throw BizException.forbidden("只能修改本人创建的题目");
        }
    }

    // ------------------------------------------------------------------
    // 审核流程
    // ------------------------------------------------------------------

    /** 表 6-2：POST /api/questions/{id}/submit-review 提交审核。 */
    @Transactional
    public QuestionVO submitReview(Long id, boolean directPublish) {
        CurrentUser user = UserContext.require();
        Question q = requireQuestion(id);
        if (!Objects.equals(q.getCreatorId(), user.getId())) {
            throw BizException.forbidden("只能提交本人创建的题目");
        }
        if (!QuestionStatus.DRAFT.name().equals(q.getStatus())) {
            throw BizException.conflict("仅草稿态题目可提交审核");
        }

        SysUser dbUser = sysUserMapper.selectById(user.getId());
        boolean canSkipReview = dbUser != null && Boolean.TRUE.equals(dbUser.getNoReviewPublish());

        String to;
        String remark;
        if (directPublish && canSkipReview) {
            // 免审直接发布：该权限由教研组长按人授予
            to = QuestionStatus.PUBLISHED.name();
            remark = "免审直接发布";
            q.setReviewerId(user.getId());
            q.setReviewedAt(LocalDateTime.now());
        } else {
            to = QuestionStatus.PENDING_REVIEW.name();
            remark = "提交审核";
        }
        String from = q.getStatus();
        q.setStatus(to);
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(q);

        statusLogService.log("QUESTION", id, from, to, remark);
        auditService.record("QUESTION_SUBMIT_REVIEW", "QUESTION", id, Map.of("to", to));
        return toVo(q);
    }

    /**
     * FR-01-05 题目审核：教研组长审核，通过后进入组卷池；退回则回到草稿并附意见。
     * AC-02：题目状态回草稿，退回意见可见。
     */
    @Transactional
    public QuestionVO review(Long id, boolean approved, String comment) {
        CurrentUser user = UserContext.require();
        if (!user.isResearchLeader()) {
            throw BizException.forbidden("仅教研组长可审核题目");
        }
        Question q = requireQuestion(id);
        if (!QuestionStatus.PENDING_REVIEW.name().equals(q.getStatus())) {
            throw BizException.conflict("仅待审题目可审核，当前状态: " + q.getStatus());
        }
        if (!approved && (comment == null || comment.isBlank())) {
            throw new BizException("退回修改必须填写退回意见");
        }

        String from = q.getStatus();
        String to = approved ? QuestionStatus.PUBLISHED.name() : QuestionStatus.DRAFT.name();
        q.setStatus(to);
        q.setReviewComment(approved ? null : comment);
        q.setReviewerId(user.getId());
        q.setReviewedAt(LocalDateTime.now());
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(q);

        statusLogService.log("QUESTION", id, from, to, approved ? "审核通过" : "退回修改: " + comment);
        auditService.record("QUESTION_REVIEW", "QUESTION", id,
                Map.of("approved", approved, "comment", comment == null ? "" : comment));
        return toVo(q);
    }

    /** 停用题目。已被试卷引用的题目不允许物理删除，只能停用。 */
    @Transactional
    public QuestionVO disable(Long id, String reason) {
        CurrentUser user = UserContext.require();
        Question q = requireQuestion(id);
        if (!Objects.equals(q.getCreatorId(), user.getId()) && !user.isResearchLeader()) {
            throw BizException.forbidden("只能停用本人创建的题目");
        }
        String from = q.getStatus();
        q.setStatus(QuestionStatus.DISABLED.name());
        q.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(q);
        statusLogService.log("QUESTION", id, from, QuestionStatus.DISABLED.name(), reason);
        auditService.record("QUESTION_DISABLE", "QUESTION", id, Map.of("reason", reason == null ? "" : reason));
        return toVo(q);
    }

    // ------------------------------------------------------------------
    // 组卷池查询
    // ------------------------------------------------------------------

    /** 只读取已发布题目（模块协作关系：组卷模块是题库的消费方）。 */
    public List<Question> publishedPool(Long subjectId, Collection<Long> excludeIds) {
        LambdaQueryWrapper<Question> qw = new LambdaQueryWrapper<Question>()
                .eq(Question::getStatus, QuestionStatus.PUBLISHED.name());
        if (excludeIds != null && !excludeIds.isEmpty()) {
            qw.notIn(Question::getId, excludeIds);
        }
        List<Question> list = questionMapper.selectList(qw);
        if (subjectId == null) {
            return list;
        }
        // 按学科过滤：题目主知识点所属学科
        Set<Long> qIds = questionIdsForSubject(subjectId, list.stream().map(Question::getId).toList());
        return list.stream().filter(q -> qIds.contains(q.getId())).collect(Collectors.toList());
    }

    public Set<Long> questionIdsForSubject(Long subjectId, Collection<Long> ids) {
        if (ids.isEmpty()) return Collections.emptySet();
        Set<Long> subjectKpIds = knowledgePointMapper.selectList(
                        new LambdaQueryWrapper<KnowledgePoint>()
                                .eq(KnowledgePoint::getSubjectId, subjectId))
                .stream().map(KnowledgePoint::getId).collect(Collectors.toSet());
        if (subjectKpIds.isEmpty()) {
            return Collections.emptySet();
        }
        return questionKpMapper.selectList(new LambdaQueryWrapper<QuestionKp>()
                .in(QuestionKp::getQuestionId, ids).in(QuestionKp::getKpId, subjectKpIds)
                .eq(QuestionKp::getIsPrimary, true)).stream()
                .map(QuestionKp::getQuestionId).collect(Collectors.toSet());
    }

    /** 查询题目的知识点关联。 */
    public List<QuestionKp> kpRelations(Long questionId) {
        return questionKpMapper.selectList(
                new LambdaQueryWrapper<QuestionKp>().eq(QuestionKp::getQuestionId, questionId));
    }

    public Map<Long, List<QuestionKp>> kpRelationsByQuestion(Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return questionKpMapper.selectList(new LambdaQueryWrapper<QuestionKp>()
                        .in(QuestionKp::getQuestionId, questionIds))
                .stream().collect(Collectors.groupingBy(QuestionKp::getQuestionId));
    }

    /** 主知识点 id（错题归集、诊断按知识点聚合时使用）。 */
    public Long primaryKpId(Long questionId) {
        QuestionKp rel = questionKpMapper.selectOne(new LambdaQueryWrapper<QuestionKp>()
                .eq(QuestionKp::getQuestionId, questionId)
                .eq(QuestionKp::getIsPrimary, true)
                .last("LIMIT 1"));
        if (rel != null) {
            return rel.getKpId();
        }
        QuestionKp any = questionKpMapper.selectOne(new LambdaQueryWrapper<QuestionKp>()
                .eq(QuestionKp::getQuestionId, questionId)
                .last("LIMIT 1"));
        return any == null ? null : any.getKpId();
    }

    /** 累加题目被考试使用的次数（组卷抽取时优先选择使用次数少的题目）。 */
    @Transactional
    public void increaseUsage(Collection<Long> questionIds) {
        for (Long qid : questionIds) {
            Question q = questionMapper.selectById(qid);
            if (q != null) {
                q.setUsageCount((q.getUsageCount() == null ? 0 : q.getUsageCount()) + 1);
                questionMapper.updateById(q);
            }
        }
    }

    /** 题目是否被试卷引用（决定是否允许物理删除）。 */
    public boolean isReferencedByPaper(Long questionId) {
        return false; // 由 PaperService 注入判断，此处保留接口语义
    }

    // ------------------------------------------------------------------
    // 内部
    // ------------------------------------------------------------------

    private void validate(QuestionSaveRequest req) {
        QuestionType type = QuestionType.of(req.getType());
        Difficulty.of(req.getDifficulty());

        if (type.requiresOptions()) {
            if (req.getOptions() == null || req.getOptions().size() < 2) {
                throw new BizException(type.getLabel() + "至少需要两个选项");
            }
        }
        if (req.getOptions() != null && !req.getOptions().isEmpty()) {
            if (req.getOptions().stream().anyMatch(o -> o == null || o.getKey() == null || o.getKey().isBlank()
                    || o.getContent() == null || o.getContent().isBlank())) throw new BizException("选项标识和内容不能为空");
            Set<String> keys = req.getOptions().stream()
                    .map(QuestionSaveRequest.Option::getKey)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            if (keys.size() != req.getOptions().size()) {
                throw new BizException("选项标识不能重复");
            }
        }
        // 判断题未显式给出选项时，使用系统默认的 T/F 选项
        if (type == QuestionType.JUDGE && (req.getOptions() == null || req.getOptions().isEmpty())) {
            req.setOptions(defaultJudgeOptions());
        }

        if (type == QuestionType.JUDGE && !keysOf(req).equals(Set.of("T", "F"))) {
            throw new BizException("判断题选项请留空或使用 T 和 F");
        }
        if (!type.hasOptions()) req.setOptions(null);
        // 校验标准答案结构与题型匹配
        Object ans = req.getAnswer();
        switch (type) {
            case SINGLE -> {
                String v = asString(ans);
                if (v == null || !keysOf(req).contains(v)) {
                    throw new BizException("单选题答案必须是某个选项标识");
                }
            }
            case MULTI -> {
                List<String> v = asStringList(ans);
                if (v == null || v.isEmpty()) {
                    throw new BizException("多选题答案不能为空");
                }
                if (!keysOf(req).containsAll(v)) {
                    throw new BizException("多选题答案必须来自选项标识");
                }
                if (new java.util.HashSet<>(v).size() < 2) {
                    throw new BizException("多选题答案至少包含两个选项");
                }
            }
            case JUDGE -> {
                String v = asString(ans);
                if (v == null || !(v.equalsIgnoreCase("T") || v.equalsIgnoreCase("F"))) {
                    throw new BizException("判断题答案必须为 T 或 F");
                }
            }
            case BLANK -> {
                List<String> v = asStringList(ans);
                if (v == null || v.isEmpty() || v.stream().allMatch(String::isBlank)) {
                    throw new BizException("填空题答案不能为空");
                }
            }
            case SHORT -> {
                String v = asString(ans);
                if (v == null || v.isBlank()) {
                    throw new BizException("简答题标准答案不能为空");
                }
                if (req.getScoringPoints() == null || req.getScoringPoints().isEmpty()) {
                    throw new BizException("简答题必须填写评分要点");
                }
                boolean badScore = req.getScoringPoints().stream()
                        .anyMatch(p -> p.getPoint() == null || p.getPoint().isBlank()
                                || p.getScore() == null || p.getScore() <= 0);
                if (badScore) {
                    throw new BizException("评分要点需包含要点文本与正整数分值");
                }
            }
        }

        if (req.getKpIds() == null || req.getKpIds().isEmpty()) {
            throw new BizException("至少关联一个知识点");
        }
        if (req.getPrimaryKpId() == null || !req.getKpIds().contains(req.getPrimaryKpId())) {
            throw new BizException("主知识点必须包含在关联知识点中");
        }
        long kpCount = knowledgePointMapper.selectCount(new LambdaQueryWrapper<KnowledgePoint>()
                .in(KnowledgePoint::getId, req.getKpIds()));
        if (kpCount != req.getKpIds().stream().distinct().count()) {
            throw new BizException("存在无效的知识点 id");
        }
    }

    private Set<String> keysOf(QuestionSaveRequest req) {
        if (req.getOptions() == null) {
            return Collections.emptySet();
        }
        return req.getOptions().stream().map(QuestionSaveRequest.Option::getKey)
                .filter(Objects::nonNull).collect(Collectors.toSet());
    }

    /** 判断题默认选项：正确 / 错误。 */
    public static List<QuestionSaveRequest.Option> defaultJudgeOptions() {
        QuestionSaveRequest.Option t = new QuestionSaveRequest.Option();
        t.setKey("T");
        t.setContent("正确");
        QuestionSaveRequest.Option f = new QuestionSaveRequest.Option();
        f.setKey("F");
        f.setContent("错误");
        return List.of(t, f);
    }

    private void applyRequest(Question q, QuestionSaveRequest req) {
        q.setType(QuestionType.of(req.getType()).name());
        q.setStem(req.getStem());
        q.setOptions(req.getOptions() == null ? null : JsonUtils.toJson(req.getOptions()));
        q.setAnswer(JsonUtils.toJson(normalizeAnswer(req.getType(), req.getAnswer())));
        q.setAnalysis(req.getAnalysis());
        q.setScoringPoints(req.getScoringPoints() == null ? null : JsonUtils.toJson(req.getScoringPoints()));
        q.setDifficulty(req.getDifficulty());
        q.setCognitiveLevel(req.getCognitiveLevel());
        q.setSource(req.getSource());
        q.setDiscrimination(req.getDiscrimination());
        q.setGradingRuleOverride(req.getGradingRuleOverride() == null
                ? null : JsonUtils.toJson(req.getGradingRuleOverride()));
    }

    /** 统一答案结构：多选与填空存数组，其余存字符串。 */
    private Object normalizeAnswer(String type, Object answer) {
        QuestionType t = QuestionType.of(type);
        return switch (t) {
            case SINGLE, JUDGE, SHORT -> asString(answer);
            case MULTI, BLANK -> asStringList(answer);
        };
    }

    public static String asString(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof String s) {
            return s;
        }
        if (v instanceof Collection<?> c) {
            return c.isEmpty() ? null : String.valueOf(c.iterator().next());
        }
        return String.valueOf(v);
    }

    public static List<String> asStringList(Object v) {
        if (v == null) {
            return null;
        }
        if (v instanceof Collection<?> c) {
            List<String> out = new ArrayList<>();
            for (Object o : c) {
                if (o != null) {
                    out.add(String.valueOf(o));
                }
            }
            return out;
        }
        if (v instanceof String s) {
            // 允许用逗号或分号分隔
            String[] parts = s.split("[,，;；]");
            List<String> out = new ArrayList<>();
            for (String p : parts) {
                if (!p.isBlank()) {
                    out.add(p.trim());
                }
            }
            return out;
        }
        return null;
    }

    private void saveKpRelations(Long questionId, QuestionSaveRequest req) {
        for (Long kpId : req.getKpIds().stream().distinct().toList()) {
            QuestionKp rel = new QuestionKp();
            rel.setQuestionId(questionId);
            rel.setKpId(kpId);
            rel.setIsPrimary(Objects.equals(kpId, req.getPrimaryKpId()));
            BigDecimal w = req.getKpWeights() == null ? null : req.getKpWeights().get(kpId);
            rel.setWeight(w == null ? BigDecimal.ONE : w);
            questionKpMapper.insert(rel);
        }
    }

    // ------------------------------------------------------------------
    // VO 转换
    // ------------------------------------------------------------------

    public QuestionVO toVo(Question q) {
        List<QuestionVO> list = toVoList(List.of(q));
        return list.isEmpty() ? null : list.get(0);
    }

    public List<QuestionVO> toVoList(List<Question> questions) {
        if (questions == null || questions.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> ids = questions.stream().map(Question::getId).toList();
        Map<Long, List<QuestionKp>> relMap = kpRelationsByQuestion(ids);

        Set<Long> kpIds = relMap.values().stream().flatMap(List::stream)
                .map(QuestionKp::getKpId).collect(Collectors.toSet());
        Map<Long, KnowledgePoint> kpMap = kpIds.isEmpty() ? Collections.emptyMap()
                : knowledgePointMapper.selectBatchIds(kpIds).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, k -> k));

        Set<Long> creatorIds = questions.stream().map(Question::getCreatorId)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, String> creatorMap = creatorIds.isEmpty() ? Collections.emptyMap()
                : sysUserMapper.selectBatchIds(creatorIds).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getRealName));

        List<QuestionVO> out = new ArrayList<>();
        for (Question q : questions) {
            QuestionVO vo = new QuestionVO();
            vo.setId(q.getId());
            vo.setType(q.getType());
            vo.setTypeLabel(QuestionType.of(q.getType()).getLabel());
            vo.setStem(q.getStem());
            vo.setOptions(JsonUtils.toList(q.getOptions(), QuestionSaveRequest.Option.class));
            vo.setAnswer(JsonUtils.toAny(q.getAnswer()));
            vo.setAnalysis(q.getAnalysis());
            vo.setScoringPoints(JsonUtils.toList(q.getScoringPoints(),
                    QuestionSaveRequest.ScoringPoint.class));
            vo.setDifficulty(q.getDifficulty());
            vo.setDifficultyLabel(Difficulty.labelOf(q.getDifficulty()));
            vo.setMeasuredDifficulty(q.getMeasuredDifficulty());
            vo.setCognitiveLevel(q.getCognitiveLevel());
            vo.setSource(q.getSource());
            vo.setDiscrimination(q.getDiscrimination());
            vo.setUsageCount(q.getUsageCount());
            vo.setStatus(q.getStatus());
            vo.setStatusLabel(QuestionStatus.valueOf(q.getStatus()).getLabel());
            vo.setCreatorId(q.getCreatorId());
            vo.setCreatorName(creatorMap.get(q.getCreatorId()));
            vo.setReviewComment(q.getReviewComment());
            vo.setReviewerId(q.getReviewerId());
            vo.setReviewedAt(q.getReviewedAt());
            vo.setCreatedAt(q.getCreatedAt());
            vo.setUpdatedAt(q.getUpdatedAt());
            vo.setGradingRuleOverride(JsonUtils.toObj(q.getGradingRuleOverride(), Map.class));

            List<QuestionVO.KpRef> refs = new ArrayList<>();
            for (QuestionKp rel : relMap.getOrDefault(q.getId(), Collections.emptyList())) {
                QuestionVO.KpRef ref = new QuestionVO.KpRef();
                ref.setKpId(rel.getKpId());
                KnowledgePoint kp = kpMap.get(rel.getKpId());
                ref.setCode(kp == null ? null : kp.getCode());
                ref.setName(kp == null ? null : kp.getName());
                ref.setIsPrimary(rel.getIsPrimary());
                ref.setWeight(rel.getWeight());
                refs.add(ref);
            }
            vo.setKnowledgePoints(refs);
            out.add(vo);
        }
        return out;
    }

    /** 供组卷与诊断模块使用：题目的主知识点。 */
    public Map<Long, Long> primaryKpMap(Collection<Long> questionIds) {
        if (questionIds == null || questionIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> map = new HashMap<>();
        List<QuestionKp> rels = questionKpMapper.selectList(new LambdaQueryWrapper<QuestionKp>()
                .in(QuestionKp::getQuestionId, questionIds));
        for (QuestionKp rel : rels) {
            if (Boolean.TRUE.equals(rel.getIsPrimary())) {
                map.put(rel.getQuestionId(), rel.getKpId());
            }
        }
        for (QuestionKp rel : rels) {
            map.putIfAbsent(rel.getQuestionId(), rel.getKpId());
        }
        return map;
    }

    /** 供导出与统计使用：按题型统计已发布题目数。 */
    public Map<String, Long> countByType() {
        List<Question> all = questionMapper.selectList(new LambdaQueryWrapper<Question>()
                .eq(Question::getStatus, QuestionStatus.PUBLISHED.name()));
        Map<String, Long> map = new LinkedHashMap<>();
        for (QuestionType t : QuestionType.values()) {
            map.put(t.name(), 0L);
        }
        for (Question q : all) {
            map.merge(q.getType(), 1L, Long::sum);
        }
        return map;
    }

    /** 角色判定辅助：是否可维护题库（教师、教研组长）。 */
    public static boolean canMaintainQuestionBank(Role role) {
        return role == Role.TEACHER || role == Role.RESEARCH_LEADER;
    }
}
