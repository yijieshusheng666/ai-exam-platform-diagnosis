package com.aiexam.module.question.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;

/** 题目表（表 6-1）。JSON 列以 String 承载，由服务层转换。 */
@TableName("question")
public class Question {

    @TableId(type = IdType.AUTO)
    private Long id;
    /** SINGLE / MULTI / JUDGE / BLANK / SHORT */
    private String type;
    private String stem;
    /** JSON: [{key,content}] */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String options;
    /** JSON: 标准答案 */
    private String answer;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String analysis;
    /** JSON: [{point,score}] 主观题评分要点 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String scoringPoints;
    /** 主观难度 1-5 */
    private Integer difficulty;
    /** 实测难度 0-1，null 表示数据不足 */
    private java.math.BigDecimal measuredDifficulty;
    private String cognitiveLevel;
    private String source;
    private java.math.BigDecimal discrimination;
    private Integer usageCount;
    /** DRAFT / PENDING_REVIEW / PUBLISHED / DISABLED */
    private String status;
    private Long creatorId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String reviewComment;
    private Long reviewerId;
    private LocalDateTime reviewedAt;
    /** JSON: 单题判分规则覆盖 */
    private String gradingRuleOverride;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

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

    public String getStem() {
        return stem;
    }

    public void setStem(String stem) {
        this.stem = stem;
    }

    public String getOptions() {
        return options;
    }

    public void setOptions(String options) {
        this.options = options;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getAnalysis() {
        return analysis;
    }

    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    public String getScoringPoints() {
        return scoringPoints;
    }

    public void setScoringPoints(String scoringPoints) {
        this.scoringPoints = scoringPoints;
    }

    public Integer getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(Integer difficulty) {
        this.difficulty = difficulty;
    }

    public java.math.BigDecimal getMeasuredDifficulty() {
        return measuredDifficulty;
    }

    public void setMeasuredDifficulty(java.math.BigDecimal measuredDifficulty) {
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

    public java.math.BigDecimal getDiscrimination() {
        return discrimination;
    }

    public void setDiscrimination(java.math.BigDecimal discrimination) {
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

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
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

    public String getGradingRuleOverride() {
        return gradingRuleOverride;
    }

    public void setGradingRuleOverride(String gradingRuleOverride) {
        this.gradingRuleOverride = gradingRuleOverride;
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
}
