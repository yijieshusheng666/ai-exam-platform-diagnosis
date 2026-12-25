package com.aiexam.module.paper.dto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 组卷约束（FR-02-01 组卷约束配置）。
 * 输入为一组约束条件：总分、题型配比、知识点配比、难度分布、以及排除条件。
 */
public class PaperConstraint {

    /** 总分 */
    private int totalScore = 100;

    /** 题型配比：每种题型的题量与每题分值 */
    private List<TypeConfig> typeConfigs = new ArrayList<>();

    /** 知识点配比：该知识点（及其后代）的分值占比下限 */
    private List<KpConfig> kpConfigs = new ArrayList<>();

    /** 难度分布：难度档 -> 占比，合计为 1 */
    private Map<Integer, Double> difficultyDist = new LinkedHashMap<>();

    /** 排除条件：近三次考试已用过的题目不重复出现 */
    private boolean excludeRecentExams = true;

    /** 排除条件：额外指定的题目 id */
    private List<Long> excludeQuestionIds = new ArrayList<>();

    /** 求解超时上限（毫秒） */
    private long timeoutMs = 4500;

    public static class TypeConfig {
        private String type;
        private int count;
        /** 每题分值 */
        private int score;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public int getCount() {
            return count;
        }

        public void setCount(int count) {
            this.count = count;
        }

        public int getScore() {
            return score;
        }

        public void setScore(int score) {
            this.score = score;
        }
    }

    public static class KpConfig {
        private Long kpId;
        /** 分值占比下限，例如 0.4 表示不低于 40% */
        private double minRatio;

        public Long getKpId() {
            return kpId;
        }

        public void setKpId(Long kpId) {
            this.kpId = kpId;
        }

        public double getMinRatio() {
            return minRatio;
        }

        public void setMinRatio(double minRatio) {
            this.minRatio = minRatio;
        }
    }

    public int getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(int totalScore) {
        this.totalScore = totalScore;
    }

    public List<TypeConfig> getTypeConfigs() {
        return typeConfigs;
    }

    public void setTypeConfigs(List<TypeConfig> typeConfigs) {
        this.typeConfigs = typeConfigs;
    }

    public List<KpConfig> getKpConfigs() {
        return kpConfigs;
    }

    public void setKpConfigs(List<KpConfig> kpConfigs) {
        this.kpConfigs = kpConfigs;
    }

    public Map<Integer, Double> getDifficultyDist() {
        return difficultyDist;
    }

    public void setDifficultyDist(Map<Integer, Double> difficultyDist) {
        this.difficultyDist = difficultyDist;
    }

    public boolean isExcludeRecentExams() {
        return excludeRecentExams;
    }

    public void setExcludeRecentExams(boolean excludeRecentExams) {
        this.excludeRecentExams = excludeRecentExams;
    }

    public List<Long> getExcludeQuestionIds() {
        return excludeQuestionIds;
    }

    public void setExcludeQuestionIds(List<Long> excludeQuestionIds) {
        this.excludeQuestionIds = excludeQuestionIds;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }
}
