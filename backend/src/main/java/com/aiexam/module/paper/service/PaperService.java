package com.aiexam.module.paper.service;

import com.aiexam.common.BizException;
import com.aiexam.common.JsonUtils;
import com.aiexam.common.enums.Difficulty;
import com.aiexam.common.enums.FlowStatus;
import com.aiexam.common.enums.QuestionType;
import com.aiexam.module.exam.entity.Exam;
import com.aiexam.module.exam.mapper.ExamMapper;
import com.aiexam.module.kp.entity.KnowledgePoint;
import com.aiexam.module.kp.mapper.KnowledgePointMapper;
import com.aiexam.module.kp.service.KnowledgePointService;
import com.aiexam.module.org.entity.Subject;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.SubjectMapper;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.service.AuditService;
import com.aiexam.module.org.service.StatusLogService;
import com.aiexam.module.paper.dto.GeneratePaperRequest;
import com.aiexam.module.paper.dto.PaperConstraint;
import com.aiexam.module.paper.dto.PaperVO;
import com.aiexam.module.paper.dto.SolveResult;
import com.aiexam.module.paper.entity.Paper;
import com.aiexam.module.paper.entity.PaperQuestion;
import com.aiexam.module.paper.mapper.PaperMapper;
import com.aiexam.module.paper.mapper.PaperQuestionMapper;
import com.aiexam.module.paper.solver.PaperSolver;
import com.aiexam.module.question.dto.QuestionSaveRequest;
import com.aiexam.module.question.entity.Question;
import com.aiexam.module.question.entity.QuestionKp;
import com.aiexam.module.question.mapper.QuestionKpMapper;
import com.aiexam.module.question.mapper.QuestionMapper;
import com.aiexam.module.question.service.QuestionService;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 组卷模块服务（FR-02-01 约束配置、FR-02-02 自动组卷、FR-02-03 试卷微调）。
 * 组卷模块是题库的消费方，只读取已发布题目，不修改题目状态。
 */
@Service
public class PaperService {

    private final PaperMapper paperMapper;
    private final PaperQuestionMapper paperQuestionMapper;
    private final QuestionMapper questionMapper;
    private final QuestionKpMapper questionKpMapper;
    private final QuestionService questionService;
    private final KnowledgePointMapper knowledgePointMapper;
    private final KnowledgePointService knowledgePointService;
    private final SubjectMapper subjectMapper;
    private final SysUserMapper sysUserMapper;
    private final ExamMapper examMapper;
    private final AuditService auditService;
    private final StatusLogService statusLogService;
    private final PaperSolver solver = new PaperSolver();

    public PaperService(PaperMapper paperMapper,
                        PaperQuestionMapper paperQuestionMapper,
                        QuestionMapper questionMapper,
                        QuestionKpMapper questionKpMapper,
                        QuestionService questionService,
                        KnowledgePointMapper knowledgePointMapper,
                        KnowledgePointService knowledgePointService,
                        SubjectMapper subjectMapper,
                        SysUserMapper sysUserMapper,
                        ExamMapper examMapper,
                        AuditService auditService,
                        StatusLogService statusLogService) {
        this.paperMapper = paperMapper;
        this.paperQuestionMapper = paperQuestionMapper;
        this.questionMapper = questionMapper;
        this.questionKpMapper = questionKpMapper;
        this.questionService = questionService;
        this.knowledgePointMapper = knowledgePointMapper;
        this.knowledgePointService = knowledgePointService;
        this.subjectMapper = subjectMapper;
        this.sysUserMapper = sysUserMapper;
        this.examMapper = examMapper;
        this.auditService = auditService;
        this.statusLogService = statusLogService;
    }

    // ------------------------------------------------------------------
    // 自动组卷
    // ------------------------------------------------------------------

    /**
     * 表 6-2：POST /api/papers/generate 按约束自动组卷。
     * 求解失败时不产生半成品试卷，仅返回缺口与调整建议。
     */
    @Transactional
    public Map<String, Object> generate(GeneratePaperRequest req) {
        CurrentUser user = UserContext.require();
        if (!user.isTeacher() && !user.isResearchLeader()) {
            throw BizException.forbidden("仅教师与教研组长可组卷");
        }

        PaperConstraint constraint = req.getConstraints();
        Set<Long> lockedIds = new HashSet<>();
        Paper existing = null;
        if (req.getPaperId() != null) {
            existing = requirePaper(req.getPaperId());
            if (!user.isResearchLeader() && !Objects.equals(existing.getCreatorId(), user.getId())) {
                throw BizException.forbidden("只能重新求解本人创建的试卷");
            }
            if (!Objects.equals(existing.getSubjectId(), req.getSubjectId())) {
                throw new BizException("重新求解不能更换学科");
            }
            // 锁定后的题目在再次求解时保持不变
            lockedIds = paperQuestionMapper.selectList(
                            new LambdaQueryWrapper<PaperQuestion>()
                                    .eq(PaperQuestion::getPaperId, existing.getId())
                                    .eq(PaperQuestion::getLocked, true))
                    .stream().map(PaperQuestion::getQuestionId).collect(Collectors.toSet());
        }

        // 排除条件：近三次考试已用过的题目不重复出现
        Set<Long> excluded = new HashSet<>();
        if (constraint.getExcludeQuestionIds() != null) {
            excluded.addAll(constraint.getExcludeQuestionIds());
        }
        if (constraint.isExcludeRecentExams()) {
            excluded.addAll(recentUsedQuestionIds(req.getSubjectId()));
        }

        List<PaperSolver.Candidate> candidates = loadCandidates(req.getSubjectId(), excluded);
        // 锁定题目必须参与求解（即使被排除条件命中），且只保留一份避免重复入卷
        if (!lockedIds.isEmpty()) {
            Set<Long> present = candidates.stream()
                    .map(c -> c.questionId).collect(Collectors.toSet());
            List<Long> missing = lockedIds.stream().filter(id -> !present.contains(id)).toList();
            if (!missing.isEmpty()) {
                candidates.addAll(toCandidates(questionMapper.selectBatchIds(missing)));
            }
            Map<Long, PaperSolver.Candidate> dedup = new LinkedHashMap<>();
            for (PaperSolver.Candidate c : candidates) {
                dedup.putIfAbsent(c.questionId, c);
            }
            candidates = new ArrayList<>(dedup.values());
        }

        PaperSolver.Context ctx = buildSolverContext(constraint);
        ctx.lockedQuestionIds = lockedIds;

        SolveResult solveResult = solver.solve(constraint, candidates, ctx);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("solveResult", solveResult);
        response.put("elapsedMs", solveResult.getElapsedMs());

        if (!solveResult.isFeasible()) {
            // 不成卷，仅返回缺口与建议
            auditService.record("PAPER_SOLVE_FAILED", "PAPER", req.getPaperId(),
                    Map.of("gapCount", solveResult.getGaps().size()));
            return response;
        }

        Paper paper = existing;
        if (paper == null) {
            paper = new Paper();
            paper.setTitle(req.getTitle());
            paper.setSubjectId(req.getSubjectId());
            paper.setTotalScore(constraint.getTotalScore());
            paper.setConstraints(JsonUtils.toJson(constraint));
            paper.setStatus(FlowStatus.PAPER_READY.name());
            paper.setCreatorId(user.getId());
            paper.setCreatedAt(LocalDateTime.now());
            paper.setUpdatedAt(LocalDateTime.now());
            paperMapper.insert(paper);
            statusLogService.log("PAPER", paper.getId(), null, FlowStatus.PAPER_READY.name(), "自动组卷成卷");
        } else {
            paper.setTitle(req.getTitle());
            paper.setSubjectId(req.getSubjectId());
            paper.setTotalScore(constraint.getTotalScore());
            paper.setConstraints(JsonUtils.toJson(constraint));
            paper.setUpdatedAt(LocalDateTime.now());
            paperMapper.updateById(paper);
            paperQuestionMapper.delete(new LambdaQueryWrapper<PaperQuestion>()
                    .eq(PaperQuestion::getPaperId, paper.getId()));
        }

        // 按题型分组顺序落库（按题目 id 去重，防止同一题重复入卷）
        int seq = 1;
        Map<Long, SolveResult.Selected> uniqueSelected = new LinkedHashMap<>();
        for (SolveResult.Selected s : solveResult.getSelected()) {
            uniqueSelected.putIfAbsent(s.getQuestionId(), s);
        }
        List<SolveResult.Selected> ordered = new ArrayList<>(uniqueSelected.values());
        ordered.sort((a, b) -> {
            int ta = typeOrder(a.getType());
            int tb = typeOrder(b.getType());
            return ta != tb ? Integer.compare(ta, tb) : Long.compare(a.getQuestionId(), b.getQuestionId());
        });
        for (SolveResult.Selected s : ordered) {
            PaperQuestion pq = new PaperQuestion();
            pq.setPaperId(paper.getId());
            pq.setQuestionId(s.getQuestionId());
            pq.setSeq(seq++);
            pq.setScore(s.getScore());
            pq.setGroupType(s.getType());
            pq.setLocked(s.isLocked());
            paperQuestionMapper.insert(pq);
        }

        auditService.record("PAPER_GENERATE", "PAPER", paper.getId(),
                Map.of("questionCount", ordered.size(), "elapsedMs", solveResult.getElapsedMs()));

        response.put("paper", getVo(paper.getId()));
        return response;
    }

    private int typeOrder(String type) {
        try {
            return QuestionType.of(type).ordinal();
        } catch (Exception e) {
            return 99;
        }
    }

    /** 近三次考试已用过的题目 id。 */
    private Set<Long> recentUsedQuestionIds(Long subjectId) {
        List<Exam> recentExams = examMapper.selectList(new LambdaQueryWrapper<Exam>()
                .orderByDesc(Exam::getStartAt)
                .last("LIMIT 3"));
        if (recentExams.isEmpty()) {
            return Collections.emptySet();
        }
        List<Long> paperIds = recentExams.stream().map(Exam::getPaperId)
                .filter(Objects::nonNull).distinct().toList();
        if (paperIds.isEmpty()) {
            return Collections.emptySet();
        }
        List<Paper> papers = paperMapper.selectBatchIds(paperIds);
        Set<Long> subjectPaperIds = papers.stream()
                .filter(p -> subjectId == null || Objects.equals(p.getSubjectId(), subjectId))
                .map(Paper::getId).collect(Collectors.toSet());
        if (subjectPaperIds.isEmpty()) {
            return Collections.emptySet();
        }
        return paperQuestionMapper.selectList(new LambdaQueryWrapper<PaperQuestion>()
                        .in(PaperQuestion::getPaperId, subjectPaperIds))
                .stream().map(PaperQuestion::getQuestionId).collect(Collectors.toSet());
    }

    private List<PaperSolver.Candidate> loadCandidates(Long subjectId, Set<Long> excluded) {
        List<Question> pool = questionService.publishedPool(subjectId, excluded);
        return toCandidates(pool);
    }

    private List<PaperSolver.Candidate> toCandidates(List<Question> questions) {
        if (questions == null || questions.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> ids = questions.stream().map(Question::getId).toList();
        Map<Long, List<QuestionKp>> relMap = questionKpMapper.selectList(
                        new LambdaQueryWrapper<QuestionKp>().in(QuestionKp::getQuestionId, ids))
                .stream().collect(Collectors.groupingBy(QuestionKp::getQuestionId));

        List<PaperSolver.Candidate> out = new ArrayList<>();
        for (Question q : questions) {
            List<QuestionKp> rels = relMap.getOrDefault(q.getId(), Collections.emptyList());
            Set<Long> kpIds = rels.stream().map(QuestionKp::getKpId).collect(Collectors.toSet());
            Long primary = rels.stream()
                    .filter(r -> Boolean.TRUE.equals(r.getIsPrimary()))
                    .map(QuestionKp::getKpId).findFirst()
                    .orElse(rels.isEmpty() ? null : rels.get(0).getKpId());

            PaperSolver.Candidate c = new PaperSolver.Candidate();
            c.questionId = q.getId();
            c.type = q.getType();
            c.difficulty = q.getDifficulty() == null ? 3 : q.getDifficulty();
            c.usageCount = q.getUsageCount() == null ? 0 : q.getUsageCount();
            c.discrimination = q.getDiscrimination() == null ? 0.0 : q.getDiscrimination().doubleValue();
            c.primaryKpId = primary;
            c.kpIds = new HashSet<>(kpIds);
            out.add(c);
        }
        return out;
    }

    private PaperSolver.Context buildSolverContext(PaperConstraint constraint) {
        PaperSolver.Context ctx = new PaperSolver.Context();
        Map<Long, String> names = knowledgePointMapper.selectList(null).stream()
                .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));
        ctx.kpNames = names;
        if (constraint.getKpConfigs() != null) {
            for (PaperConstraint.KpConfig kc : constraint.getKpConfigs()) {
                ctx.kpSubtree.put(kc.getKpId(),
                        new HashSet<>(knowledgePointService.descendantIds(kc.getKpId())));
            }
        }
        return ctx;
    }

    // ------------------------------------------------------------------
    // 试卷微调
    // ------------------------------------------------------------------

    /** 表 6-2：PUT /api/papers/{id}/questions 试卷微调（替换、增删、调序、调整分值、锁定）。 */
    @Transactional
    public PaperVO adjust(Long paperId, GeneratePaperRequest.AdjustRequest req) {
        CurrentUser user = UserContext.require();
        Paper paper = requirePaper(paperId);
        if (!Objects.equals(paper.getCreatorId(), user.getId()) && !user.isResearchLeader()) {
            throw BizException.forbidden("只能微调本人创建的试卷");
        }
        if (req.getQuestions() == null || req.getQuestions().isEmpty()) {
            throw new BizException("试卷至少需要保留一道题");
        }

        Set<Long> qIds = req.getQuestions().stream()
                .map(GeneratePaperRequest.AdjustItem::getQuestionId).collect(Collectors.toSet());
        if (qIds.size() != req.getQuestions().size()) {
            throw new BizException("试卷中不能重复出现同一道题");
        }
        List<Question> questions = questionMapper.selectBatchIds(qIds);
        if (questions.size() != qIds.size()) {
            throw new BizException("存在无效的题目 id");
        }
        if (!questionService.questionIdsForSubject(paper.getSubjectId(), qIds).containsAll(qIds)) {
            throw new BizException("题目学科与试卷不一致");
        }
        for (Question q : questions) {
            if (!"PUBLISHED".equals(q.getStatus())) {
                throw new BizException("只有已发布题目可进入试卷，题目 " + q.getId() + " 状态为 " + q.getStatus());
            }
        }
        Set<Integer> seqs = req.getQuestions().stream()
                .map(GeneratePaperRequest.AdjustItem::getSeq).collect(Collectors.toSet());
        if (seqs.size() != req.getQuestions().size()) {
            throw new BizException("题序不能重复");
        }

        paperQuestionMapper.delete(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, paperId));

        int total = 0;
        for (GeneratePaperRequest.AdjustItem item : req.getQuestions()) {
            Question q = questions.stream()
                    .filter(x -> Objects.equals(x.getId(), item.getQuestionId()))
                    .findFirst().orElseThrow();
            if (item.getScore() == null || item.getScore() <= 0) {
                throw new BizException("分值必须为正整数");
            }
            PaperQuestion pq = new PaperQuestion();
            pq.setPaperId(paperId);
            pq.setQuestionId(item.getQuestionId());
            pq.setSeq(item.getSeq());
            pq.setScore(item.getScore());
            pq.setGroupType(q.getType());
            pq.setLocked(item.getLocked() != null && item.getLocked());
            paperQuestionMapper.insert(pq);
            total += item.getScore();
        }

        paper.setTotalScore(total);
        paper.setUpdatedAt(LocalDateTime.now());
        paperMapper.updateById(paper);

        auditService.record("PAPER_ADJUST", "PAPER", paperId,
                Map.of("questionCount", req.getQuestions().size(), "totalScore", total));
        return getVo(paperId);
    }

    // ------------------------------------------------------------------
    // 查询
    // ------------------------------------------------------------------

    public Paper requirePaper(Long id) {
        Paper p = paperMapper.selectById(id);
        if (p == null) {
            throw BizException.notFound("试卷不存在");
        }
        return p;
    }

    public List<Paper> list(Long subjectId, Long creatorId) {
        LambdaQueryWrapper<Paper> qw = new LambdaQueryWrapper<>();
        if (subjectId != null) {
            qw.eq(Paper::getSubjectId, subjectId);
        }
        if (creatorId != null) {
            qw.eq(Paper::getCreatorId, creatorId);
        }
        qw.orderByDesc(Paper::getId);
        return paperMapper.selectList(qw);
    }

    public PaperVO getVo(Long id) {
        Paper paper = requirePaper(id);
        PaperVO vo = new PaperVO();
        vo.setId(paper.getId());
        vo.setTitle(paper.getTitle());
        vo.setSubjectId(paper.getSubjectId());
        Subject subject = paper.getSubjectId() == null ? null : subjectMapper.selectById(paper.getSubjectId());
        vo.setSubjectName(subject == null ? null : subject.getName());
        vo.setTotalScore(paper.getTotalScore());
        vo.setStatus(paper.getStatus());
        vo.setCreatorId(paper.getCreatorId());
        SysUser creator = paper.getCreatorId() == null ? null : sysUserMapper.selectById(paper.getCreatorId());
        vo.setCreatorName(creator == null ? null : creator.getRealName());
        vo.setCreatedAt(paper.getCreatedAt());
        vo.setUpdatedAt(paper.getUpdatedAt());
        vo.setConstraints(JsonUtils.toObj(paper.getConstraints(), PaperConstraint.class));

        List<PaperQuestion> pqs = paperQuestionMapper.selectList(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, id)
                .orderByAsc(PaperQuestion::getSeq));
        if (!pqs.isEmpty()) {
            List<Long> qIds = pqs.stream().map(PaperQuestion::getQuestionId).toList();
            Map<Long, Question> qMap = questionMapper.selectBatchIds(qIds).stream()
                    .collect(Collectors.toMap(Question::getId, q -> q));
            Map<Long, Long> primaryMap = questionService.primaryKpMap(qIds);
            Map<Long, String> kpNames = knowledgePointMapper.selectList(null).stream()
                    .collect(Collectors.toMap(KnowledgePoint::getId, KnowledgePoint::getName));

            for (PaperQuestion pq : pqs) {
                Question q = qMap.get(pq.getQuestionId());
                if (q == null) {
                    continue;
                }
                PaperVO.Item item = new PaperVO.Item();
                item.setQuestionId(q.getId());
                item.setSeq(pq.getSeq());
                item.setScore(pq.getScore());
                item.setType(q.getType());
                item.setTypeLabel(QuestionType.of(q.getType()).getLabel());
                item.setLocked(pq.getLocked());
                item.setDifficulty(q.getDifficulty());
                item.setDifficultyLabel(Difficulty.labelOf(q.getDifficulty()));
                item.setStem(q.getStem());
                item.setOptions(JsonUtils.toList(q.getOptions(), QuestionSaveRequest.Option.class));
                item.setAnswer(JsonUtils.toAny(q.getAnswer()));
                item.setAnalysis(q.getAnalysis());
                item.setScoringPoints(JsonUtils.toList(q.getScoringPoints(),
                        QuestionSaveRequest.ScoringPoint.class));
                Long primary = primaryMap.get(q.getId());
                item.setPrimaryKpId(primary);
                item.setPrimaryKpName(primary == null ? null : kpNames.get(primary));
                item.setDiscrimination(q.getDiscrimination());
                item.setUsageCount(q.getUsageCount());
                vo.getQuestions().add(item);
            }
        }
        vo.setIntegrity(integrityCheck(id));
        return vo;
    }

    // ------------------------------------------------------------------
    // 发布前完整性检查
    // ------------------------------------------------------------------

    /**
     * 发布前完整性检查（第四章（二））：
     * 总分是否为百分制（或按配置）、题型分值合计是否等于总分、
     * 每道题是否都有标准答案、主观题是否都有评分要点。检查不通过不允许发布。
     */
    public PaperVO.IntegrityCheck integrityCheck(Long paperId) {
        Paper paper = requirePaper(paperId);
        PaperVO.IntegrityCheck check = new PaperVO.IntegrityCheck();
        List<String> problems = new ArrayList<>();

        List<PaperQuestion> pqs = paperQuestionMapper.selectList(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, paperId));
        if (pqs.isEmpty()) {
            problems.add("试卷中没有题目");
        }

        int sum = pqs.stream().mapToInt(PaperQuestion::getScore).sum();
        if (paper.getTotalScore() == null || sum != paper.getTotalScore()) {
            problems.add("题型分值合计（" + sum + " 分）不等于试卷总分（"
                    + paper.getTotalScore() + " 分）");
        }

        List<Long> qIds = pqs.stream().map(PaperQuestion::getQuestionId).toList();
        if (!qIds.isEmpty()) {
            Map<Long, Question> qMap = questionMapper.selectBatchIds(qIds).stream()
                    .collect(Collectors.toMap(Question::getId, q -> q));
            Set<Long> validIds = questionService.questionIdsForSubject(paper.getSubjectId(), qIds);
            for (Long qid : qIds) {
                Question q = qMap.get(qid);
                if (q == null) {
                    problems.add("题目 " + qid + " 不存在");
                    continue;
                }
                if (!"PUBLISHED".equals(q.getStatus()) || !validIds.contains(qid)) {
                    problems.add("题目 " + qid + " 未发布或学科不匹配");
                }
                if (q.getAnswer() == null || q.getAnswer().isBlank()) {
                    problems.add("题目 " + qid + " 缺少标准答案");
                }
                if (QuestionType.of(q.getType()).isSubjective()) {
                    if (q.getScoringPoints() == null || q.getScoringPoints().isBlank()) {
                        problems.add("主观题 " + qid + " 缺少评分要点");
                    }
                }
            }
        }

        check.setProblems(problems);
        check.setPassed(problems.isEmpty());
        return check;
    }

    /** 题目是否被试卷引用。 */
    public boolean isReferencedByPaper(Long questionId) {
        return paperQuestionMapper.selectCount(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getQuestionId, questionId)) > 0;
    }

    /** 试卷题目清单（供考试模块做快照）。 */
    public List<PaperQuestion> paperQuestions(Long paperId) {
        return paperQuestionMapper.selectList(new LambdaQueryWrapper<PaperQuestion>()
                .eq(PaperQuestion::getPaperId, paperId)
                .orderByAsc(PaperQuestion::getSeq));
    }

    /** 考试发布时累加题目使用次数。 */
    @Transactional
    public void increaseUsageForPaper(Long paperId) {
        List<Long> qIds = paperQuestions(paperId).stream()
                .map(PaperQuestion::getQuestionId).toList();
        questionService.increaseUsage(qIds);
    }

    /** 试卷按题型统计（用于报表）。 */
    public Map<String, Integer> scoreByType(Long paperId) {
        Map<String, Integer> map = new LinkedHashMap<>();
        for (PaperQuestion pq : paperQuestions(paperId)) {
            map.merge(pq.getGroupType(), pq.getScore(), Integer::sum);
        }
        return map;
    }

    /** 供统计使用：试卷内各知识点分值。 */
    public Map<Long, Integer> scoreByKp(Long paperId) {
        List<PaperQuestion> pqs = paperQuestions(paperId);
        List<Long> qIds = pqs.stream().map(PaperQuestion::getQuestionId).toList();
        Map<Long, Long> primary = questionService.primaryKpMap(qIds);
        Map<Long, Integer> map = new HashMap<>();
        for (PaperQuestion pq : pqs) {
            Long kp = primary.get(pq.getQuestionId());
            if (kp != null) {
                map.merge(kp, pq.getScore(), Integer::sum);
            }
        }
        return map;
    }

    /** 用于知识点占比展示。 */
    public BigDecimal kpScoreRatio(Long paperId, Long kpId) {
        Map<Long, Integer> byKp = scoreByKp(paperId);
        Paper paper = requirePaper(paperId);
        if (paper.getTotalScore() == null || paper.getTotalScore() == 0) {
            return BigDecimal.ZERO;
        }
        int score = byKp.getOrDefault(kpId, 0);
        return BigDecimal.valueOf(score)
                .divide(BigDecimal.valueOf(paper.getTotalScore()), 4, java.math.RoundingMode.HALF_UP);
    }
}
