package com.aiexam.module.question.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 题目录入 / 修改请求（FR-01-02、FR-01-03）。
 * 答案结构随题型而定：
 *   SINGLE / JUDGE  字符串，如 "A"、"T"
 *   MULTI           字符串数组，如 ["A","C"]
 *   BLANK           字符串数组（多个等价答案）
 *   SHORT           字符串（标准答案文本）
 */
public class QuestionSaveRequest {

    @NotBlank(message = "题型不能为空")
    private String type;

    @NotBlank(message = "题干不能为空")
    private String stem;

    private List<Option> options;

    @NotNull(message = "标准答案不能为空")
    private Object answer;

    private String analysis;

    private List<ScoringPoint> scoringPoints;

    @NotNull(message = "难度不能为空")
    private Integer difficulty;

    private String cognitiveLevel;
    private String source;
    private BigDecimal discrimination;

    /** 关联知识点 id 列表 */
    @NotEmpty(message = "至少关联一个知识点")
    private List<Long> kpIds;

    /** 主知识点 id，必须在 kpIds 中 */
    @NotNull(message = "必须指定主知识点")
    private Long primaryKpId;

    /** 可选：各知识点权重，缺省为 1.0 */
    private Map<Long, BigDecimal> kpWeights;

    /** 可选：单题判分规则覆盖 */
    private Map<String, String> gradingRuleOverride;

    public static class Option {
        private String key;
        private String content;

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }

        public String getContent() {
            return content;
        }

        public void setContent(String content) {
            this.content = content;
        }
    }

    public static class ScoringPoint {
        /** 评分要点文本 */
        private String point;
        /** 该要点分值 */
        private Integer score;

        public String getPoint() {
            return point;
        }

        public void setPoint(String point) {
            this.point = point;
        }

        public Integer getScore() {
            return score;
        }

        public void setScore(Integer score) {
            this.score = score;
        }
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getStem() {
        return stem;
    }

    public void setStem(String stem) {
        this.stem = stem;
    }

    public List<Option> getOptions() {
        return options;
    }

    public void setOptions(List<Option> options) {
        this.options = options;
    }

    public Object getAnswer() {
        return answer;
    }

    public void setAnswer(Object answer) {
        this.answer = answer;
    }

    public String getAnalysis() {
        return analysis;
    }

    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    public List<ScoringPoint> getScoringPoints() {
        return scoringPoints;
    }

    public void setScoringPoints(List<ScoringPoint> scoringPoints) {
        this.scoringPoints = scoringPoints;
    }

    public Integer getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(Integer difficulty) {
        this.difficulty = difficulty;
    }

    public String getCognitiveLevel() {
        return cognitiveLevel;
    }

    public void setCognitiveLevel(String cognitiveLevel) {
        this.cognitiveLevel = cognitiveLevel;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public BigDecimal getDiscrimination() {
        return discrimination;
    }

    public void setDiscrimination(BigDecimal discrimination) {
        this.discrimination = discrimination;
    }

    public List<Long> getKpIds() {
        return kpIds;
    }

    public void setKpIds(List<Long> kpIds) {
        this.kpIds = kpIds;
    }

    public Long getPrimaryKpId() {
        return primaryKpId;
    }

    public void setPrimaryKpId(Long primaryKpId) {
        this.primaryKpId = primaryKpId;
    }

    public Map<Long, BigDecimal> getKpWeights() {
        return kpWeights;
    }

    public void setKpWeights(Map<Long, BigDecimal> kpWeights) {
        this.kpWeights = kpWeights;
    }

    public Map<String, String> getGradingRuleOverride() {
        return gradingRuleOverride;
    }

    public void setGradingRuleOverride(Map<String, String> gradingRuleOverride) {
        this.gradingRuleOverride = gradingRuleOverride;
    }
}
