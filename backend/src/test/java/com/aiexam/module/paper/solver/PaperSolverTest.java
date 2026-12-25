package com.aiexam.module.paper.solver;

import com.aiexam.module.paper.dto.PaperConstraint;
import com.aiexam.module.paper.dto.SolveResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 组卷求解器单元测试（可维护性要求：组卷求解属于核心逻辑，需有单元测试覆盖）。
 */
class PaperSolverTest {

    private final PaperSolver solver = new PaperSolver();

    private static PaperConstraint constraint(int totalScore, String... types) {
        PaperConstraint c = new PaperConstraint();
        c.setTotalScore(totalScore);
        for (int i = 0; i < types.length; i += 3) {
            PaperConstraint.TypeConfig tc = new PaperConstraint.TypeConfig();
            tc.setType(types[i]);
            tc.setCount(Integer.parseInt(types[i + 1]));
            tc.setScore(Integer.parseInt(types[i + 2]));
            c.getTypeConfigs().add(tc);
        }
        return c;
    }

    private static PaperSolver.Candidate cand(long id, String type, int difficulty,
                                              int usage, double discrimination, Long kp) {
        Set<Long> kps = new HashSet<>();
        kps.add(kp);
        return new PaperSolver.Candidate(id, type, difficulty, usage, discrimination, kp, kps);
    }

    private static PaperSolver.Context ctx(Map<Long, String> kpNames, Map<Long, Set<Long>> subtree) {
        PaperSolver.Context c = new PaperSolver.Context();
        c.kpNames = kpNames;
        c.kpSubtree = subtree;
        return c;
    }

    // ------------------------------------------------------------------

    @Test
    @DisplayName("题型分值合计不等于总分时不可行，不成卷")
    void shouldRejectWhenScoreSumMismatch() {
        PaperConstraint c = constraint(100, "SINGLE", "10", "3"); // 30 分
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.5, 1L));
        }
        SolveResult r = solver.solve(c, pool, ctx(Map.of(1L, "知识点1"), Map.of()));
        assertFalse(r.isFeasible());
        assertTrue(r.getSelected().isEmpty());
        assertFalse(r.getGaps().isEmpty());
        assertTrue(r.getGaps().get(0).getMessage().contains("不等于总分"));
    }

    @Test
    @DisplayName("难度分布合计不为 1 时不可行")
    void shouldRejectWhenDifficultyDistNotSumToOne() {
        PaperConstraint c = constraint(30, "SINGLE", "10", "3");
        c.setDifficultyDist(Map.of(1, 0.5, 3, 0.3));
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.5, 1L));
        }
        SolveResult r = solver.solve(c, pool, ctx(Map.of(1L, "知识点1"), Map.of()));
        assertFalse(r.isFeasible());
        assertTrue(r.getGaps().get(0).getMessage().contains("难度分布合计"));
    }

    @Test
    @DisplayName("题量不足时列出缺口并给出三种处置建议，不成卷")
    void shouldReportGapWithThreeSuggestions() {
        PaperConstraint c = constraint(30, "SINGLE", "10", "3");
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.5, 1L));
        }
        SolveResult r = solver.solve(c, pool, ctx(Map.of(1L, "三角函数"), Map.of()));
        assertFalse(r.isFeasible(), "题量不足必须报告不可行");
        assertTrue(r.getSelected().isEmpty(), "不产生半成品试卷");
        assertEquals(1, r.getGaps().size());
        SolveResult.Gap gap = r.getGaps().get(0);
        assertEquals(6, gap.getShortage());
        assertNotNull(gap.getSuggestRelaxDifficulty());
        assertNotNull(gap.getSuggestReplaceKp());
        assertNotNull(gap.getSuggestReduceTypeWeight());
        assertTrue(gap.getMessage().contains("还缺"));
    }

    @Test
    @DisplayName("某知识点题量为零且要求占比时报告知识点缺口")
    void shouldReportKnowledgePointGap() {
        PaperConstraint c = constraint(30, "SINGLE", "10", "3");
        PaperConstraint.KpConfig kc = new PaperConstraint.KpConfig();
        kc.setKpId(9L);
        kc.setMinRatio(0.5);
        c.getKpConfigs().add(kc);

        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.5, 1L));
        }
        SolveResult r = solver.solve(c, pool, ctx(Map.of(9L, "立体几何"), Map.of()));
        assertFalse(r.isFeasible());
        assertTrue(r.getGaps().stream().anyMatch(g -> g.getKpId() != null && g.getKpId() == 9L));
    }

    @Test
    @DisplayName("约束满足时成卷，题型题量与总分符合约束")
    void shouldSolveWhenFeasible() {
        PaperConstraint c = constraint(30, "SINGLE", "10", "3");
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.5, 1L));
        }
        SolveResult r = solver.solve(c, pool, ctx(Map.of(1L, "知识点1"), Map.of()));
        assertTrue(r.isFeasible());
        assertEquals(10, r.getSelected().size());
        assertEquals(30, r.getSelected().stream().mapToInt(SolveResult.Selected::getScore).sum());
        assertTrue(r.getGaps().isEmpty());
    }

    @Test
    @DisplayName("抽取优先选择使用次数少、区分度高的题目")
    void shouldPreferLowUsageAndHighDiscrimination() {
        PaperConstraint c = constraint(9, "SINGLE", "3", "3");
        List<PaperSolver.Candidate> pool = List.of(
                cand(1L, "SINGLE", 3, 10, 0.90, 1L),  // 使用多
                cand(2L, "SINGLE", 3, 0, 0.20, 1L),   // 使用少但区分度低
                cand(3L, "SINGLE", 3, 0, 0.80, 1L),   // 使用少且区分度高
                cand(4L, "SINGLE", 3, 0, 0.95, 1L),   // 使用少且区分度最高
                cand(5L, "SINGLE", 3, 1, 0.99, 1L));
        SolveResult r = solver.solve(c, new ArrayList<>(pool), ctx(Map.of(1L, "知识点1"), Map.of()));
        assertTrue(r.isFeasible());
        Set<Long> picked = r.getSelected().stream()
                .map(SolveResult.Selected::getQuestionId).collect(Collectors.toSet());
        assertTrue(picked.contains(4L), "应选中使用次数少且区分度最高的题目");
        assertTrue(picked.contains(3L));
        assertFalse(picked.contains(1L), "使用次数多的题目应排在后面");
    }

    @Test
    @DisplayName("锁定题目在再次求解时保持不变")
    void shouldKeepLockedQuestions() {
        PaperConstraint c = constraint(9, "SINGLE", "3", "3");
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            pool.add(cand(i, "SINGLE", 3, i, 0.5, 1L));
        }
        PaperSolver.Context ctx = ctx(Map.of(1L, "知识点1"), Map.of());
        ctx.lockedQuestionIds = Set.of(8L, 9L);

        SolveResult r = solver.solve(c, pool, ctx);
        assertTrue(r.isFeasible());
        Set<Long> picked = r.getSelected().stream()
                .map(SolveResult.Selected::getQuestionId).collect(Collectors.toSet());
        assertTrue(picked.contains(8L));
        assertTrue(picked.contains(9L));
        assertTrue(r.getSelected().stream()
                .filter(s -> s.getQuestionId() == 8L || s.getQuestionId() == 9L)
                .allMatch(SolveResult.Selected::isLocked));
    }

    @Test
    @DisplayName("锁定题目数超过约束题量时不可行")
    void shouldRejectWhenLockedExceedsCount() {
        PaperConstraint c = constraint(6, "SINGLE", "2", "3");
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.5, 1L));
        }
        PaperSolver.Context ctx = ctx(Map.of(1L, "知识点1"), Map.of());
        ctx.lockedQuestionIds = Set.of(1L, 2L, 3L);
        SolveResult r = solver.solve(c, pool, ctx);
        assertFalse(r.isFeasible());
        assertTrue(r.getGaps().get(0).getMessage().contains("锁定"));
    }

    @Test
    @DisplayName("求解过程确定性：相同输入两次求解结果完全一致")
    void shouldBeDeterministic() {
        PaperConstraint c = constraint(30, "SINGLE", "10", "3");
        c.setDifficultyDist(Map.of(1, 0.2, 3, 0.6, 4, 0.2));
        List<PaperSolver.Candidate> pool = new ArrayList<>();
        for (int i = 1; i <= 40; i++) {
            pool.add(cand(i, "SINGLE", 1 + (i % 5), i % 7, (i % 10) / 10.0, 1L + (i % 3)));
        }
        SolveResult r1 = solver.solve(c, new ArrayList<>(pool), ctx(Map.of(), Map.of()));
        SolveResult r2 = solver.solve(c, new ArrayList<>(pool), ctx(Map.of(), Map.of()));
        assertEquals(r1.isFeasible(), r2.isFeasible());
        assertEquals(
                r1.getSelected().stream().map(SolveResult.Selected::getQuestionId).toList(),
                r2.getSelected().stream().map(SolveResult.Selected::getQuestionId).toList(),
                "相同输入必须得到相同结果");
    }

    @Test
    @DisplayName("知识点配比达标：优先补足未达标的知识点")
    void shouldMeetKnowledgePointRatio() {
        PaperConstraint c = constraint(30, "SINGLE", "10", "3");
        PaperConstraint.KpConfig kc = new PaperConstraint.KpConfig();
        kc.setKpId(2L);
        kc.setMinRatio(0.5); // 至少 15 分
        c.getKpConfigs().add(kc);

        List<PaperSolver.Candidate> pool = new ArrayList<>();
        // 知识点 1 有 8 道（低优先级），知识点 2 有 5 道（高使用次数，优先级低）
        for (int i = 1; i <= 8; i++) {
            pool.add(cand(i, "SINGLE", 3, 0, 0.9, 1L));
        }
        for (int i = 101; i <= 105; i++) {
            pool.add(cand(i, "SINGLE", 3, 5, 0.1, 2L));
        }

        SolveResult r = solver.solve(c, pool, ctx(
                Map.of(1L, "知识点1", 2L, "知识点2"),
                Map.of(2L, Set.of(2L))));
        assertTrue(r.isFeasible());
        long kp2Score = r.getSelected().stream()
                .filter(s -> s.getPrimaryKpId() != null && s.getPrimaryKpId() == 2L)
                .mapToLong(SolveResult.Selected::getScore).sum();
        assertTrue(kp2Score >= 15, "知识点2 分值应不低于 15 分，实际 " + kp2Score);
    }

    @Test
    @DisplayName("中文数字文案：缺口数量表述正确")
    void shouldRenderChineseNumerals() {
        assertEquals("一", PaperSolver.cn(1));
        assertEquals("二", PaperSolver.cn(2));
        assertEquals("九", PaperSolver.cn(9));
        assertEquals("十", PaperSolver.cn(10));
        assertEquals("十二", PaperSolver.cn(12));
        assertEquals("二十", PaperSolver.cn(20));
        assertEquals("二十五", PaperSolver.cn(25));
    }
}
