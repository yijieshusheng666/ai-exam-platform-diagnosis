package com.aiexam.module.diagnosis.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 诊断结果表（表 6-1）。 */
@TableName("diagnosis")
public class Diagnosis {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long examId;
    private Long studentId;
    private Long kpId;
    /** 掌握度 0-100 */
    private BigDecimal mastery;
    /** HIGH / MEDIUM / LOW */
    private String confidence;
    /** MASTERED / BASIC / WEAK / NOT_MASTERED */
    private String level;
    private BigDecimal scoreRate;
    private Integer questionCount;
    private Integer avgDurationSec;
    private Integer difficultyCoverage;
    /** JSON：错误类型分布 */
    private String errorTypeDist;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getExamId() {
        return examId;
    }

    public void setExamId(Long examId) {
        this.examId = examId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Long getKpId() {
        return kpId;
    }

    public void setKpId(Long kpId) {
        this.kpId = kpId;
    }

    public BigDecimal getMastery() {
        return mastery;
    }

    public void setMastery(BigDecimal mastery) {
        this.mastery = mastery;
    }

    public String getConfidence() {
        return confidence;
    }

    public void setConfidence(String confidence) {
        this.confidence = confidence;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }

    public BigDecimal getScoreRate() {
        return scoreRate;
    }

    public void setScoreRate(BigDecimal scoreRate) {
        this.scoreRate = scoreRate;
    }

    public Integer getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(Integer questionCount) {
        this.questionCount = questionCount;
    }

    public Integer getAvgDurationSec() {
        return avgDurationSec;
    }

    public void setAvgDurationSec(Integer avgDurationSec) {
        this.avgDurationSec = avgDurationSec;
    }

    public Integer getDifficultyCoverage() {
        return difficultyCoverage;
    }

    public void setDifficultyCoverage(Integer difficultyCoverage) {
        this.difficultyCoverage = difficultyCoverage;
    }

    public String getErrorTypeDist() {
        return errorTypeDist;
    }

    public void setErrorTypeDist(String errorTypeDist) {
        this.errorTypeDist = errorTypeDist;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
