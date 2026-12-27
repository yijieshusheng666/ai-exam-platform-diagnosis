package com.aiexam.module.grading.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 评分记录表（表 6-1）。 */
@TableName("grading")
public class Grading {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    private Long questionId;
    /** 客观题自动判分结果 */
    private BigDecimal autoScore;
    /** 模型建议分（仅参考） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal aiScore;
    /** JSON：要点比对表 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String aiDetail;
    /** NOT_APPLICABLE / SUCCEEDED / FAILED / SKIPPED */
    private String aiStatus;
    /** 最终分（以教师确认为准） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal finalScore;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String comment;
    private Boolean needsManual;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long graderId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime gradedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public void setSessionId(Long sessionId) {
        this.sessionId = sessionId;
    }

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public BigDecimal getAutoScore() {
        return autoScore;
    }

    public void setAutoScore(BigDecimal autoScore) {
        this.autoScore = autoScore;
    }

    public BigDecimal getAiScore() {
        return aiScore;
    }

    public void setAiScore(BigDecimal aiScore) {
        this.aiScore = aiScore;
    }

    public String getAiDetail() {
        return aiDetail;
    }

    public void setAiDetail(String aiDetail) {
        this.aiDetail = aiDetail;
    }

    public String getAiStatus() {
        return aiStatus;
    }

    public void setAiStatus(String aiStatus) {
        this.aiStatus = aiStatus;
    }

    public BigDecimal getFinalScore() {
        return finalScore;
    }

    public void setFinalScore(BigDecimal finalScore) {
        this.finalScore = finalScore;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public Boolean getNeedsManual() {
        return needsManual;
    }

    public void setNeedsManual(Boolean needsManual) {
        this.needsManual = needsManual;
    }

    public Long getGraderId() {
        return graderId;
    }

    public void setGraderId(Long graderId) {
        this.graderId = graderId;
    }

    public LocalDateTime getGradedAt() {
        return gradedAt;
    }

    public void setGradedAt(LocalDateTime gradedAt) {
        this.gradedAt = gradedAt;
    }
}
