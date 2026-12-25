package com.aiexam.module.paper.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 组卷求解结果（FR-02-02 自动组卷）。
 * 题量不足或约束冲突时不存在可行解，必须明确报告不可行而非生成劣质试卷；
 * 此时 feasible=false，不产生半成品试卷。
 */
public class SolveResult {

    /** 是否可行（可行才成卷） */
    private boolean feasible;

    /** 选中的题目（按题型分组内顺序） */
    private List<Selected> selected = new ArrayList<>();

    /** 缺口清单：不可行时列出具体缺口 */
    private List<Gap> gaps = new ArrayList<>();

    /** 超时后未完全满足的约束 */
    private List<String> unsatisfied = new ArrayList<>();

    /** 提示性说明（不影响成卷），例如锁定题目导致难度分布偏移 */
    private List<String> notes = new ArrayList<>();

    /** 求解耗时（毫秒） */
    private long elapsedMs;

    /** 是否因超时返回当前最优解 */
    private boolean timedOut;

    public static class Selected {
        private Long questionId;
        private String type;
        private int score;
        private int difficulty;
        private Long primaryKpId;
        private boolean locked;

        public Long getQuestionId() {
            return questionId;
        }

        public void setQuestionId(Long questionId) {
            this.questionId = questionId;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public int getScore() {
            return score;
        }

        public void setScore(int score) {
            this.score = score;
        }

        public int getDifficulty() {
            return difficulty;
        }

        public void setDifficulty(int difficulty) {
            this.difficulty = difficulty;
        }

        public Long getPrimaryKpId() {
            return primaryKpId;
        }

        public void setPrimaryKpId(Long primaryKpId) {
            this.primaryKpId = primaryKpId;
        }

        public boolean isLocked() {
            return locked;
        }

        public void setLocked(boolean locked) {
            this.locked = locked;
        }
    }

    /** 缺口条目，含三种处置建议。 */
    public static class Gap {
        private String type;
        private Integer difficulty;
        private Long kpId;
        private String kpName;
        private int required;
        private int available;
        private int shortage;
        /** 例如「较难档的三角函数题还缺两道」 */
        private String message;
        /** 放宽难度 */
        private String suggestRelaxDifficulty;
        /** 替换知识点 */
        private String suggestReplaceKp;
        /** 降低该题型分值占比 */
        private String suggestReduceTypeWeight;

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public Integer getDifficulty() {
            return difficulty;
        }

        public void setDifficulty(Integer difficulty) {
            this.difficulty = difficulty;
        }

        public Long getKpId() {
            return kpId;
        }

        public void setKpId(Long kpId) {
            this.kpId = kpId;
        }

        public String getKpName() {
            return kpName;
        }

        public void setKpName(String kpName) {
            this.kpName = kpName;
        }

        public int getRequired() {
            return required;
        }

        public void setRequired(int required) {
            this.required = required;
        }

        public int getAvailable() {
            return available;
        }

        public void setAvailable(int available) {
            this.available = available;
        }

        public int getShortage() {
            return shortage;
        }

        public void setShortage(int shortage) {
            this.shortage = shortage;
        }

        public String getMessage() {
            return message;
        }

        public void setMessage(String message) {
            this.message = message;
        }

        public String getSuggestRelaxDifficulty() {
            return suggestRelaxDifficulty;
        }

        public void setSuggestRelaxDifficulty(String suggestRelaxDifficulty) {
            this.suggestRelaxDifficulty = suggestRelaxDifficulty;
        }

        public String getSuggestReplaceKp() {
            return suggestReplaceKp;
        }

        public void setSuggestReplaceKp(String suggestReplaceKp) {
            this.suggestReplaceKp = suggestReplaceKp;
        }

        public String getSuggestReduceTypeWeight() {
            return suggestReduceTypeWeight;
        }

        public void setSuggestReduceTypeWeight(String suggestReduceTypeWeight) {
            this.suggestReduceTypeWeight = suggestReduceTypeWeight;
        }
    }

    public boolean isFeasible() {
        return feasible;
    }

    public void setFeasible(boolean feasible) {
        this.feasible = feasible;
    }

    public List<Selected> getSelected() {
        return selected;
    }

    public void setSelected(List<Selected> selected) {
        this.selected = selected;
    }

    public List<Gap> getGaps() {
        return gaps;
    }

    public void setGaps(List<Gap> gaps) {
        this.gaps = gaps;
    }

    public List<String> getUnsatisfied() {
        return unsatisfied;
    }

    public void setUnsatisfied(List<String> unsatisfied) {
        this.unsatisfied = unsatisfied;
    }

    public List<String> getNotes() {
        return notes;
    }

    public void setNotes(List<String> notes) {
        this.notes = notes;
    }

    public long getElapsedMs() {
        return elapsedMs;
    }

    public void setElapsedMs(long elapsedMs) {
        this.elapsedMs = elapsedMs;
    }

    public boolean isTimedOut() {
        return timedOut;
    }

    public void setTimedOut(boolean timedOut) {
        this.timedOut = timedOut;
    }
}
