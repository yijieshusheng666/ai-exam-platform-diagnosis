package com.aiexam.module.question.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 题目详情视图（教师端）。 */
public class QuestionVO {

    private Long id;
    private String type;
    private String typeLabel;
    private String stem;
    private List<QuestionSaveRequest.Option> options;
    private Object answer;
    private String analysis;
    private List<QuestionSaveRequest.ScoringPoint> scoringPoints;
    private Integer difficulty;
    private String difficultyLabel;
    private BigDecimal measuredDifficulty;
    private String cognitiveLevel;
    private String source;
    private BigDecimal discrimination;
    private Integer usageCount;
    private String status;
    private String statusLabel;
    private Long creatorId;
    private String creatorName;
    private String reviewComment;
    private Long reviewerId;
    private LocalDateTime reviewedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<KpRef> knowledgePoints;
    private Map<String, String> gradingRuleOverride;

    public static class KpRef {
        private Long kpId;
        private String code;
        private String name;
        private Boolean isPrimary;
        private BigDecimal weight;

        public Long getKpId() {
            return kpId;
        }

        public void setKpId(Long kpId) {
            this.kpId = kpId;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public Boolean getIsPrimary() {
            return isPrimary;
        }

        public void setIsPrimary(Boolean isPrimary) {
            this.isPrimary = isPrimary;
        }

        public BigDecimal getWeight() {
            return weight;
        }

        public void setWeight(BigDecimal weight) {
            this.weight = weight;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTypeLabel() {
        return typeLabel;
    }

    public void setTypeLabel(String typeLabel) {
        this.typeLabel = typeLabel;
    }

    public String getStem() {
        return stem;
    }

    public void setStem(String stem) {
        this.stem = stem;
    }

    public List<QuestionSaveRequest.Option> getOptions() {
        return options;
    }

    public void setOptions(List<QuestionSaveRequest.Option> options) {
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

    public List<QuestionSaveRequest.ScoringPoint> getScoringPoints() {
        return scoringPoints;
    }

    public void setScoringPoints(List<QuestionSaveRequest.ScoringPoint> scoringPoints) {
        this.scoringPoints = scoringPoints;
    }

    public Integer getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(Integer difficulty) {
        this.difficulty = difficulty;
    }

    public String getDifficultyLabel() {
        return difficultyLabel;
    }

    public void setDifficultyLabel(String difficultyLabel) {
        this.difficultyLabel = difficultyLabel;
    }

    public BigDecimal getMeasuredDifficulty() {
        return measuredDifficulty;
    }

    public void setMeasuredDifficulty(BigDecimal measuredDifficulty) {
        this.measuredDifficulty = measuredDifficulty;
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

    public Integer getUsageCount() {
        return usageCount;
    }

    public void setUsageCount(Integer usageCount) {
        this.usageCount = usageCount;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getStatusLabel() {
        return statusLabel;
    }

    public void setStatusLabel(String statusLabel) {
        this.statusLabel = statusLabel;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public String getReviewComment() {
        return reviewComment;
    }

    public void setReviewComment(String reviewComment) {
        this.reviewComment = reviewComment;
    }

    public Long getReviewerId() {
        return reviewerId;
    }

    public void setReviewerId(Long reviewerId) {
        this.reviewerId = reviewerId;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public List<KpRef> getKnowledgePoints() {
        return knowledgePoints;
    }

    public void setKnowledgePoints(List<KpRef> knowledgePoints) {
        this.knowledgePoints = knowledgePoints;
    }

    public Map<String, String> getGradingRuleOverride() {
        return gradingRuleOverride;
    }

    public void setGradingRuleOverride(Map<String, String> gradingRuleOverride) {
        this.gradingRuleOverride = gradingRuleOverride;
    }
}
