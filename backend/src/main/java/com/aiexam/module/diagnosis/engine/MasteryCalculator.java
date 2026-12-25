package com.aiexam.module.diagnosis.engine;

import com.aiexam.common.enums.Confidence;
import com.aiexam.common.enums.Difficulty;
import com.aiexam.common.enums.MasteryLevel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 指标计算层：掌握度、置信度等基础指标的确定性计算（第五章 5. 学情诊断）。
 *
 * 诊断的基本单元是知识点。对每个知识点，统计该学生在相关题目上的得分率、
 * 作答用时、错误类型分布，结合题目难度做加权，得到掌握度分值（零到一百）。
 *
 * 指标计算层不依赖模型，保证诊断结果可复现：不引入随机因素，
 * 同一批数据多次计算应得到相同结果（AC-12）。
 *
 * 加权公式：
 *   w(q)        = 难度系数(difficulty) × 知识点权重(question_kp.weight)
 *   scoreRate   = Σ w(q)·得分率(q) / Σ w(q)
 *   mastery     = scoreRate × 100
 * 未答题目按零分计。
 */
public final class MasteryCalculator {

    private MasteryCalculator() {
    }

    /** 单题观测数据。 */
    public static class Observation {
        public Long questionId;
        /** 题目难度 1-5 */
        public int difficulty;
        /** 该题在本知识点上的权重 */
        public double kpWeight = 1.0;
        /** 该题满分 */
        public double fullScore;
        /** 该题最终得分（未答为 0） */
        public double finalScore;
        /** 是否实际作答（用于置信度中的有效作答数量） */
        public boolean answered;
        /** 该题作答用时（秒） */
        public int durationSec;
        /** 错误类型：NONE / WRONG / PARTIAL / BLANK_MISMATCH / UNANSWERED */
        public String errorType = "NONE";

        public Observation() {
        }

        public Observation(Long questionId, int difficulty, double kpWeight, double fullScore,
                           double finalScore, boolean answered, int durationSec, String errorType) {
            this.questionId = questionId;
            this.difficulty = difficulty;
            this.kpWeight = kpWeight;
            this.fullScore = fullScore;
            this.finalScore = finalScore;
            this.answered = answered;
            this.durationSec = durationSec;
            this.errorType = errorType;
        }
    }

    /** 单个知识点的计算结果。 */
    public static class Result {
        public double mastery;
        public double scoreRate;
        public int questionCount;
        public int avgDurationSec;
        public int difficultyCoverage;
        public String confidence;
        public String level;
        public Map<String, Integer> errorTypeDist = new LinkedHashMap<>();
    }

    /**
     * 计算某学生在某知识点上的掌握度。
     *
     * @param observations 该知识点下的全部相关题目观测
     */
    public static Result calculate(List<Observation> observations) {
        Result r = new Result();
        if (observations == null || observations.isEmpty()) {
            r.mastery = 0;
            r.scoreRate = 0;
            r.questionCount = 0;
            r.avgDurationSec = 0;
            r.difficultyCoverage = 0;
            r.confidence = Confidence.LOW.name();
            r.level = MasteryLevel.NOT_MASTERED.name();
            return r;
        }

        double weightedScoreRate = 0;
        double weightSum = 0;
        int answeredCount = 0;
        long durationSum = 0;
        int durationCount = 0;
        Set<Integer> difficulties = new LinkedHashSet<>();
        Map<String, Integer> errorDist = new LinkedHashMap<>();

        for (Observation o : observations) {
            double rate = o.fullScore <= 0 ? 0 : clamp(o.finalScore / o.fullScore, 0, 1);
            double diffWeight = safeDifficultyWeight(o.difficulty);
            double kpWeight = o.kpWeight <= 0 ? 1.0 : o.kpWeight;
            double w = diffWeight * kpWeight;

            weightedScoreRate += w * rate;
            weightSum += w;

            if (o.answered) {
                answeredCount++;
            }
            if (o.durationSec > 0) {
                durationSum += o.durationSec;
                durationCount++;
            }
            difficulties.add(o.difficulty);
            String et = o.errorType == null ? "NONE" : o.errorType;
            errorDist.merge(et, 1, Integer::sum);
        }

        double scoreRate = weightSum <= 0 ? 0 : weightedScoreRate / weightSum;
        r.scoreRate = round4(scoreRate);
        r.mastery = round2(scoreRate * 100);
        r.questionCount = answeredCount;
        r.avgDurationSec = durationCount == 0 ? 0 : (int) Math.round((double) durationSum / durationCount);
        r.difficultyCoverage = difficulties.size();
        r.confidence = Confidence.judge(answeredCount, difficulties.size()).name();
        r.level = MasteryLevel.ofScore(r.mastery).name();
        r.errorTypeDist = errorDist;
        return r;
    }

    private static double safeDifficultyWeight(int difficulty) {
        try {
            return Difficulty.weightOf(difficulty);
        } catch (IllegalArgumentException e) {
            return 1.0;
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static double round2(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static double round4(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    /**
     * 薄弱项排序：掌握度越低越靠前；未掌握排在薄弱之前（AC-13 要求未掌握排在首位）。
     * 掌握度相同时按有效作答题数多的优先，再按知识点 id 兜底，保证确定性。
     */
    public static List<Result> sortWeakFirst(List<Result> results, List<Long> kpIds) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            idx.add(i);
        }
        idx.sort((a, b) -> {
            Result ra = results.get(a);
            Result rb = results.get(b);
            int c = Integer.compare(levelRank(ra.level), levelRank(rb.level));
            if (c != 0) {
                return c;
            }
            c = Double.compare(ra.mastery, rb.mastery);
            if (c != 0) {
                return c;
            }
            c = Integer.compare(rb.questionCount, ra.questionCount);
            if (c != 0) {
                return c;
            }
            long ka = kpIds == null || a >= kpIds.size() ? a : kpIds.get(a);
            long kb = kpIds == null || b >= kpIds.size() ? b : kpIds.get(b);
            return Long.compare(ka, kb);
        });
        List<Result> out = new ArrayList<>();
        for (int i : idx) {
            out.add(results.get(i));
        }
        return out;
    }

    /** 未掌握 0，薄弱 1，基本掌握 2，已掌握 3。 */
    public static int levelRank(String level) {
        return switch (level) {
            case "NOT_MASTERED" -> 0;
            case "WEAK" -> 1;
            case "BASIC" -> 2;
            case "MASTERED" -> 3;
            default -> 4;
        };
    }
}
