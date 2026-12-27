package com.aiexam.module.paper.solver;

import com.aiexam.module.paper.dto.PaperConstraint;
import com.aiexam.module.paper.dto.SolveResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自动组卷求解器（FR-02-02）。
 *
 * 求解过程按题型分组独立进行：
 *   1. 先按知识点与难度把候选题目分桶；
 *   2. 再按约束声明的数量从各桶抽取；
 *   3. 抽取时优先选择使用次数少、区分度高的题目。
 *
 * 若某桶题量不足，不强行成卷，而是明确列出缺口并给出三种处置建议：
 * 放宽难度、替换知识点、降低该题型分值占比。
 *
 * 求解过程完全确定性：不引入随机因素，相同输入得到相同结果。
 */
public class PaperSolver {

    /** 候选题目（与持久化层解耦，便于单元测试）。 */
    public static class Candidate {
        public Long questionId;
        public String type;
        public int difficulty;
        public int usageCount;
        /** 区分度，缺省按 0 处理 */
        public double discrimination;
        public Long primaryKpId;
        /** 该题关联的全部知识点 id */
        public Set<Long> kpIds = new HashSet<>();

        public Candidate() {
        }

        public Candidate(Long questionId, String type, int difficulty, int usageCount,
                         double discrimination, Long primaryKpId, Set<Long> kpIds) {
            this.questionId = questionId;
            this.type = type;
            this.difficulty = difficulty;
            this.usageCount = usageCount;
            this.discrimination = discrimination;
            this.primaryKpId = primaryKpId;
            this.kpIds = kpIds == null ? new HashSet<>() : new HashSet<>(kpIds);
        }
    }

    /** 求解上下文：锁定题目、知识点子树与名称。 */
    public static class Context {
        /** 已锁定题目 id，再次求解时保持不变 */
        public Set<Long> lockedQuestionIds = new HashSet<>();
        /** 知识点 id -> 其子树内全部知识点 id */
        public Map<Long, Set<Long>> kpSubtree = new HashMap<>();
        /** 知识点 id -> 名称，用于缺口文案 */
        public Map<Long, String> kpNames = new HashMap<>();
    }

    /** 抽取优先级：使用次数少优先，区分度高优先，题目 id 兜底保证确定性。 */
    private static final Comparator<Candidate> PRIORITY =
            Comparator.comparingInt((Candidate c) -> c.usageCount)
                    .thenComparing(Comparator.comparingDouble((Candidate c) -> c.discrimination).reversed())
                    .thenComparing(c -> c.questionId);

    public SolveResult solve(PaperConstraint constraint, List<Candidate> candidates, Context ctx) {
        long start = System.currentTimeMillis();
        SolveResult result = new SolveResult();
        Context context = ctx == null ? new Context() : ctx;

        // ---------------- 1. 约束自检 ----------------
        String selfCheckError = validateConstraint(constraint);
        if (selfCheckError != null) {
            result.setFeasible(false);
            result.getGaps().add(gapMessageOnly(selfCheckError));
            result.setElapsedMs(System.currentTimeMillis() - start);
            return result;
        }

        Map<String, PaperConstraint.TypeConfig> typeConfigMap = new LinkedHashMap<>();
        for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
            typeConfigMap.put(tc.getType(), tc);
        }

        // ---------------- 2. 分离锁定题目与候选池 ----------------
        List<Candidate> locked = new ArrayList<>();
        List<Candidate> pool = new ArrayList<>();
        for (Candidate c : candidates) {
            if (context.lockedQuestionIds.contains(c.questionId)) {
                locked.add(c);
            } else {
                pool.add(c);
            }
        }

        // 锁定题目按题型统计
        Map<String, Integer> lockedCountByType = new HashMap<>();
        Map<String, Map<Integer, Integer>> lockedCountByTypeDiff = new HashMap<>();
        for (Candidate c : locked) {
            lockedCountByType.merge(c.type, 1, Integer::sum);
            lockedCountByTypeDiff
                    .computeIfAbsent(c.type, k -> new HashMap<>())
                    .merge(c.difficulty, 1, Integer::sum);
        }

        // ---------------- 3. 按题型、难度分桶 ----------------
        // bucket[type][difficulty] -> 候选列表
        Map<String, Map<Integer, List<Candidate>>> bucket = new HashMap<>();
        for (Candidate c : pool) {
            if (!typeConfigMap.containsKey(c.type)) {
                continue;
            }
            bucket.computeIfAbsent(c.type, k -> new HashMap<>())
                    .computeIfAbsent(c.difficulty, k -> new ArrayList<>())
                    .add(c);
        }
        for (Map<Integer, List<Candidate>> byDiff : bucket.values()) {
            for (List<Candidate> list : byDiff.values()) {
                list.sort(PRIORITY);
            }
        }

        // ---------------- 4. 题型题量校验 ----------------
        Map<String, Integer> remainingCount = new LinkedHashMap<>();
        int totalQuestions = 0;
        for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
            int count = tc.getCount();
            totalQuestions += count;
            int lockedCount = lockedCountByType.getOrDefault(tc.getType(), 0);
            if (lockedCount > count) {
                result.setFeasible(false);
                result.getGaps().add(gap(
                        tc.getType(), null, null, null,
                        count, lockedCount, lockedCount - count,
                        "「" + typeLabel(tc.getType()) + "」锁定的题目数（" + lockedCount
                                + " 道）超过约束声明的题量（" + count + " 道）"));
                result.setElapsedMs(System.currentTimeMillis() - start);
                return result;
            }
            remainingCount.put(tc.getType(), count - lockedCount);
        }

        // ---------------- 5. 难度目标分配 ----------------
        // 难度分布是整卷约束：先求各难度档的全卷目标题数，再分配到各题型。
        // target[type][difficulty] = 该题型该难度档应抽取的题数（不含锁定题）
        Map<String, Map<Integer, Integer>> target = new LinkedHashMap<>();
        for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
            target.put(tc.getType(), new HashMap<>());
        }
        Map<Integer, Double> dist = constraint.getDifficultyDist();
        boolean useDifficulty = dist != null && !dist.isEmpty();

        // capacity[type][difficulty] = 该题型该难度档的可用候选数
        Map<String, Map<Integer, Integer>> capacity = new HashMap<>();
        for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
            Map<Integer, List<Candidate>> byDiff = bucket.getOrDefault(tc.getType(), Map.of());
            Map<Integer, Integer> cap = new HashMap<>();
            for (Map.Entry<Integer, List<Candidate>> e : byDiff.entrySet()) {
                cap.put(e.getKey(), e.getValue().size());
            }
            capacity.put(tc.getType(), cap);
        }

        boolean hasGap = false;

        if (useDifficulty) {
            int needTotal = remainingCount.values().stream().mapToInt(Integer::intValue).sum();
            Map<Integer, Integer> globalTarget = allocateGlobal(needTotal, dist);
            // 锁定题目按其实际难度先行扣减
            for (Map.Entry<String, Map<Integer, Integer>> e : lockedCountByTypeDiff.entrySet()) {
                for (Map.Entry<Integer, Integer> de : e.getValue().entrySet()) {
                    globalTarget.merge(de.getKey(), -de.getValue(), (a, b) -> Math.max(0, a + b));
                }
            }

            List<Integer> diffs = new ArrayList<>(globalTarget.keySet());
            diffs.sort((a, b) -> {
                double da = dist.getOrDefault(a, 0.0);
                double db = dist.getOrDefault(b, 0.0);
                int c = Double.compare(db, da);
                return c != 0 ? c : Integer.compare(a, b);
            });

            // 第一轮：按难度目标分配到各题型
            for (Integer d : diffs) {
                int need = globalTarget.getOrDefault(d, 0);
                if (need <= 0) {
                    continue;
                }
                List<String> types = new ArrayList<>(remainingCount.keySet());
                types.sort((a, b) -> Integer.compare(
                        capacity.getOrDefault(b, Map.of()).getOrDefault(d, 0),
                        capacity.getOrDefault(a, Map.of()).getOrDefault(d, 0)));
                for (String t : types) {
                    if (need <= 0) {
                        break;
                    }
                    int cap = capacity.getOrDefault(t, Map.of()).getOrDefault(d, 0)
                            - target.get(t).getOrDefault(d, 0);
                    int assign = Math.min(need, Math.min(cap, remainingCount.get(t)));
                    if (assign > 0) {
                        target.get(t).merge(d, assign, Integer::sum);
                        remainingCount.merge(t, -assign, Integer::sum);
                        need -= assign;
                    }
                }
                if (need > 0) {
                    hasGap = true;
                    int available = 0;
                    for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
                        available += capacity.getOrDefault(tc.getType(), Map.of())
                                .getOrDefault(d, 0);
                    }
                    result.getGaps().add(gap(null, d, null, null,
                            globalTarget.getOrDefault(d, 0), available, need,
                            difficultyLabel(d) + "档的题目还缺 " + cn(need) + "道"));
                }
            }

            // 第二轮：题型题量仍不足时，从该题型剩余候选中补足
            for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
                String t = tc.getType();
                int remain = remainingCount.get(t);
                if (remain <= 0) {
                    continue;
                }
                Map<Integer, Integer> cap = capacity.getOrDefault(t, Map.of());
                List<Integer> ds = new ArrayList<>(cap.keySet());
                ds.sort((a, b) -> Integer.compare(
                        cap.get(b) - target.get(t).getOrDefault(b, 0),
                        cap.get(a) - target.get(t).getOrDefault(a, 0)));
                for (Integer d : ds) {
                    if (remain <= 0) {
                        break;
                    }
                    int free = cap.get(d) - target.get(t).getOrDefault(d, 0);
                    int assign = Math.min(remain, free);
                    if (assign > 0) {
                        target.get(t).merge(d, assign, Integer::sum);
                        remain -= assign;
                    }
                }
                remainingCount.put(t, remain);
            }
        } else {
            // 不限制难度分布时，各题型按自身候选补足
            for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
                String t = tc.getType();
                int remain = remainingCount.get(t);
                Map<Integer, Integer> cap = capacity.getOrDefault(t, Map.of());
                List<Integer> ds = new ArrayList<>(cap.keySet());
                ds.sort(Integer::compareTo);
                for (Integer d : ds) {
                    if (remain <= 0) {
                        break;
                    }
                    int assign = Math.min(remain, cap.get(d));
                    if (assign > 0) {
                        target.get(t).put(d, assign);
                        remain -= assign;
                    }
                }
                remainingCount.put(t, remain);
            }
        }

        // ---------------- 6. 缺口检测 ----------------
        for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
            String t = tc.getType();
            int remain = remainingCount.get(t);
            if (remain > 0) {
                hasGap = true;
                int available = capacity.getOrDefault(t, Map.of()).values().stream()
                        .mapToInt(Integer::intValue).sum();
                result.getGaps().add(gap(t, null, null, null,
                        tc.getCount(), available, remain,
                        "「" + typeLabel(t) + "」题目还缺 " + cn(remain) + "道"));
            }
        }

        // 知识点配比可行性
        Map<Long, Integer> kpRequiredScore = new LinkedHashMap<>();
        Map<Long, Integer> kpLockedScore = new HashMap<>();
        for (PaperConstraint.KpConfig kc : constraint.getKpConfigs()) {
            int required = (int) Math.ceil(kc.getMinRatio() * constraint.getTotalScore());
            kpRequiredScore.put(kc.getKpId(), required);
            int lockedScore = 0;
            for (Candidate c : locked) {
                if (matchesKp(c, kc.getKpId(), context)) {
                    lockedScore += scoreOf(c.type, typeConfigMap);
                }
            }
            kpLockedScore.put(kc.getKpId(), lockedScore);
        }

        for (PaperConstraint.KpConfig kc : constraint.getKpConfigs()) {
            int required = kpRequiredScore.get(kc.getKpId());
            int lockedScore = kpLockedScore.getOrDefault(kc.getKpId(), 0);
            int availableScore = 0;
            for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
                Map<Integer, List<Candidate>> byDiffBucket = bucket.getOrDefault(tc.getType(), Map.of());
                for (List<Candidate> list : byDiffBucket.values()) {
                    for (Candidate c : list) {
                        if (matchesKp(c, kc.getKpId(), context)) {
                            availableScore += tc.getScore();
                        }
                    }
                }
            }
            if (lockedScore + availableScore < required) {
                hasGap = true;
                String kpName = context.kpNames.getOrDefault(kc.getKpId(), "指定知识点");
                result.getGaps().add(gap(null, null, kc.getKpId(), kpName,
                        required, lockedScore + availableScore,
                        required - lockedScore - availableScore,
                        kpName + "的分值还缺 " + (required - lockedScore - availableScore) + " 分"));
            }
        }

        if (hasGap) {
            result.setFeasible(false);
            result.setElapsedMs(System.currentTimeMillis() - start);
            return result;
        }

        // ---------------- 6. 抽取 ----------------
        long deadline = start + Math.max(500, Math.min(5000, constraint.getTimeoutMs()));
        Map<Long, Integer> kpAchieved = new HashMap<>(kpLockedScore);
        List<Candidate> chosen = new ArrayList<>(locked);
        Set<Long> chosenIds = new HashSet<>();
        for (Candidate c : locked) {
            chosenIds.add(c.questionId);
        }

        boolean timedOut = false;
        outer:
        for (PaperConstraint.TypeConfig tc : constraint.getTypeConfigs()) {
            Map<Integer, Integer> byDiff = target.get(tc.getType());
            Map<Integer, List<Candidate>> byDiffBucket = bucket.getOrDefault(tc.getType(), Map.of());
            List<Integer> diffs = new ArrayList<>(byDiff.keySet());
            diffs.sort(Integer::compareTo);

            for (Integer d : diffs) {
                int need = byDiff.get(d);
                if (need <= 0) {
                    continue;
                }
                List<Candidate> list = new ArrayList<>(
                        byDiffBucket.getOrDefault(d, List.of()));

                // 第一轮：优先补足未达标的知识点配比
                for (Map.Entry<Long, Integer> req : kpRequiredScore.entrySet()) {
                    Long kpId = req.getKey();
                    int unmet = req.getValue() - kpAchieved.getOrDefault(kpId, 0);
                    if (unmet <= 0) {
                        continue;
                    }
                    for (Candidate c : list) {
                        if (need <= 0) {
                            break;
                        }
                        if (chosenIds.contains(c.questionId) || !matchesKp(c, kpId, context)) {
                            continue;
                        }
                        if (System.currentTimeMillis() > deadline) {
                            timedOut = true;
                            break outer;
                        }
                        chosen.add(c);
                        chosenIds.add(c.questionId);
                        need--;
                        accumulate(kpAchieved, c, typeConfigMap, context, constraint);
                    }
                }

                // 第二轮：按优先级补足剩余题量
                for (Candidate c : list) {
                    if (need <= 0) {
                        break;
                    }
                    if (chosenIds.contains(c.questionId)) {
                        continue;
                    }
                    if (System.currentTimeMillis() > deadline) {
                        timedOut = true;
                        break outer;
                    }
                    chosen.add(c);
                    chosenIds.add(c.questionId);
                    need--;
                    accumulate(kpAchieved, c, typeConfigMap, context, constraint);
                }

                if (need > 0) {
                    // 理论上可行性检查已排除，兜底记录未满足约束
                    result.getUnsatisfied().add("「" + typeLabel(tc.getType()) + "」"
                            + (d == -1 ? "" : difficultyLabel(d) + "档") + "仍缺 " + need + " 道");
                }
            }
        }

        // ---------------- 7. 组装结果 ----------------
        for (Candidate c : chosen) {
            SolveResult.Selected s = new SolveResult.Selected();
            s.setQuestionId(c.questionId);
            s.setType(c.type);
            s.setScore(scoreOf(c.type, typeConfigMap));
            s.setDifficulty(c.difficulty);
            s.setPrimaryKpId(c.primaryKpId);
            s.setLocked(context.lockedQuestionIds.contains(c.questionId));
            result.getSelected().add(s);
        }

        for (Map.Entry<Long, Integer> req : kpRequiredScore.entrySet()) {
            int achieved = kpAchieved.getOrDefault(req.getKey(), 0);
            if (achieved < req.getValue()) {
                String kpName = context.kpNames.getOrDefault(req.getKey(), "指定知识点");
                result.getUnsatisfied().add(kpName + "分值占比未达标：实际 " + achieved
                        + " 分，要求不低于 " + req.getValue() + " 分");
            }
        }

        result.setTimedOut(timedOut);
        result.setFeasible(!timedOut && result.getUnsatisfied().isEmpty());
        result.setElapsedMs(System.currentTimeMillis() - start);

        // 锁定题目会使实际难度分布偏离声明值，属预期行为，仅作提示不影响成卷
        if (useDifficulty && !locked.isEmpty()) {
            Map<Integer, Integer> achieved = new LinkedHashMap<>();
            for (Candidate c : chosen) {
                achieved.merge(c.difficulty, 1, Integer::sum);
            }
            List<String> drifts = new ArrayList<>();
            for (Map.Entry<Integer, Double> e : dist.entrySet()) {
                int expected = (int) Math.round(totalQuestions * e.getValue());
                int actual = achieved.getOrDefault(e.getKey(), 0);
                if (actual != expected) {
                    drifts.add(difficultyLabel(e.getKey()) + "档 目标 " + expected
                            + " 道、实际 " + actual + " 道");
                }
            }
            if (!drifts.isEmpty()) {
                result.getNotes().add("锁定题目保持不变，难度分布与声明值存在偏移：" + String.join("；", drifts));
            }
        }
        return result;
    }

    // ------------------------------------------------------------------
    // 辅助
    // ------------------------------------------------------------------

    private String validateConstraint(PaperConstraint c) {
        if (c.getTotalScore() <= 0) {
            return "总分必须大于 0";
        }
        if (c.getTypeConfigs() == null || c.getTypeConfigs().isEmpty()) {
            return "至少需要配置一种题型";
        }
        long sum = 0;
        java.util.Set<String> types = new java.util.HashSet<>();
        for (PaperConstraint.TypeConfig tc : c.getTypeConfigs()) {
            if (tc == null || tc.getType() == null || !types.add(tc.getType())) return "题型不能为空或重复";
            if (tc.getCount() <= 0) {
                return "题型「" + typeLabel(tc.getType()) + "」的题量必须大于 0";
            }
            if (tc.getScore() <= 0) {
                return "题型「" + typeLabel(tc.getType()) + "」的每题分值必须大于 0";
            }
            sum += (long) tc.getCount() * tc.getScore();
        }
        if (sum != c.getTotalScore()) {
            return "题型分值合计（" + sum + " 分）不等于总分（" + c.getTotalScore() + " 分）";
        }
        if (c.getDifficultyDist() != null && !c.getDifficultyDist().isEmpty()) {
            double total = 0;
            for (Map.Entry<Integer, Double> e : c.getDifficultyDist().entrySet()) {
                if (e.getKey() == null || e.getKey() < 1 || e.getKey() > 5) {
                    return "难度分布只接受 1-5 档";
                }
                if (e.getValue() == null || e.getValue() < 0) {
                    return "难度占比不能为负";
                }
                total += e.getValue();
            }
            if (Math.abs(total - 1.0) > 0.001) {
                return "难度分布合计必须为 1，当前为 " + total;
            }
        }
        if (c.getKpConfigs() != null) {
            for (PaperConstraint.KpConfig kc : c.getKpConfigs()) {
                if (kc.getKpId() == null) {
                    return "知识点配比必须指定知识点";
                }
                if (kc.getMinRatio() <= 0 || kc.getMinRatio() > 1) {
                    return "知识点占比下限需在 (0,1] 之间";
                }
            }
        }
        return null;
    }

    /**
     * 按难度分布把 need 道题分配到各难度档（全卷口径），采用最大余数法保证整数和等于 need。
     */
    private Map<Integer, Integer> allocateGlobal(int need, Map<Integer, Double> dist) {
        Map<Integer, Integer> result = new LinkedHashMap<>();
        if (need <= 0) {
            return result;
        }
        List<Map.Entry<Integer, Double>> entries = new ArrayList<>(dist.entrySet());
        entries.sort(Map.Entry.comparingByKey());

        Map<Integer, Double> remainders = new LinkedHashMap<>();
        int floorSum = 0;
        for (Map.Entry<Integer, Double> e : entries) {
            double v = need * e.getValue();
            int f = (int) Math.floor(v);
            remainders.put(e.getKey(), v - f);
            result.put(e.getKey(), f);
            floorSum += f;
        }
        int remainder = need - floorSum;
        List<Map.Entry<Integer, Double>> byRemainder = new ArrayList<>(remainders.entrySet());
        byRemainder.sort((a, b) -> {
            int cmp = Double.compare(b.getValue(), a.getValue());
            return cmp != 0 ? cmp : Integer.compare(a.getKey(), b.getKey());
        });
        int i = 0;
        while (remainder > 0 && !byRemainder.isEmpty()) {
            result.merge(byRemainder.get(i % byRemainder.size()).getKey(), 1, Integer::sum);
            remainder--;
            i++;
        }
        return result;
    }

    private boolean matchesKp(Candidate c, Long kpId, Context ctx) {
        Set<Long> subtree = ctx.kpSubtree.get(kpId);
        if (subtree == null) {
            return c.kpIds.contains(kpId) || kpId.equals(c.primaryKpId);
        }
        for (Long id : c.kpIds) {
            if (subtree.contains(id)) {
                return true;
            }
        }
        return subtree.contains(c.primaryKpId);
    }

    private void accumulate(Map<Long, Integer> kpAchieved, Candidate c,
                            Map<String, PaperConstraint.TypeConfig> typeConfigMap,
                            Context ctx, PaperConstraint constraint) {
        int score = scoreOf(c.type, typeConfigMap);
        for (PaperConstraint.KpConfig kc : constraint.getKpConfigs()) {
            if (matchesKp(c, kc.getKpId(), ctx)) {
                kpAchieved.merge(kc.getKpId(), score, Integer::sum);
            }
        }
    }

    private int scoreOf(String type, Map<String, PaperConstraint.TypeConfig> typeConfigMap) {
        PaperConstraint.TypeConfig tc = typeConfigMap.get(type);
        return tc == null ? 0 : tc.getScore();
    }

    private SolveResult.Gap gap(String type, Integer difficulty, Long kpId, String kpName,
                                int required, int available, int shortage, String message) {
        SolveResult.Gap g = new SolveResult.Gap();
        g.setType(type);
        g.setDifficulty(difficulty);
        g.setKpId(kpId);
        g.setKpName(kpName);
        g.setRequired(required);
        g.setAvailable(available);
        g.setShortage(shortage);
        g.setMessage(message);
        // 三种处置建议：放宽难度、替换知识点、降低该题型分值占比
        g.setSuggestRelaxDifficulty("放宽难度：允许相邻难度档的题目补位");
        g.setSuggestReplaceKp("替换知识点：改为题量更充足的知识点");
        g.setSuggestReduceTypeWeight("降低该题型分值占比：减少该题型题量或下调每题分值");
        return g;
    }

    private SolveResult.Gap gapMessageOnly(String message) {
        return gap(null, null, null, null, 0, 0, 0, message);
    }

    private static String typeLabel(String type) {
        try {
            return com.aiexam.common.enums.QuestionType.of(type).getLabel();
        } catch (Exception e) {
            return type;
        }
    }

    private static String difficultyLabel(int d) {
        try {
            return com.aiexam.common.enums.Difficulty.labelOf(d);
        } catch (Exception e) {
            return String.valueOf(d);
        }
    }

    /** 中文数字，用于「还缺两道」这类文案。 */
    static String cn(int n) {
        String[] digits = {"零", "一", "二", "三", "四", "五", "六", "七", "八", "九"};
        if (n <= 0) {
            return String.valueOf(n);
        }
        if (n < 10) {
            return digits[n];
        }
        if (n < 20) {
            return "十" + (n % 10 == 0 ? "" : digits[n % 10]);
        }
        if (n < 100) {
            int tens = n / 10;
            int unit = n % 10;
            return digits[tens] + "十" + (unit == 0 ? "" : digits[unit]);
        }
        return String.valueOf(n);
    }
}
