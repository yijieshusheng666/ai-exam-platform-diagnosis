package com.aiexam.module.exam.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 考试计划视图。 */
public class ExamVO {

    private Long id;
    private Long paperId;
    private String paperTitle;
    private String title;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private Integer duration;
    private Boolean allowEarlySubmit;
    private Boolean proctorEnabled;
    private String status;
    private Boolean scorePublished;
    private Long creatorId;
    private LocalDateTime createdAt;
    private List<Long> classIds = new ArrayList<>();
    private List<String> classNames = new ArrayList<>();
    private Integer totalScore;
    private Integer questionCount;

    /** 当前用户在该考试下的会话状态（学生端使用） */
    private Long sessionId;
    private java.math.BigDecimal myScore;
    private String submitType;
    public java.math.BigDecimal getMyScore() { return myScore; }
    public void setMyScore(java.math.BigDecimal value) { myScore = value; }
    public String getSubmitType() { return submitType; }
    public void setSubmitType(String value) { submitType = value; }
    private String sessionStatus;
    private LocalDateTime sessionStartedAt;
    private LocalDateTime sessionDeadlineAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPaperId() {
        return paperId;
    }

    public void setPaperId(Long paperId) {
        this.paperId = paperId;
    }

    public String getPaperTitle() {
        return paperTitle;
    }

    public void setPaperTitle(String paperTitle) {
        this.paperTitle = paperTitle;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public void setStartAt(LocalDateTime startAt) {
        this.startAt = startAt;
    }

    public LocalDateTime getEndAt() {
        return endAt;
    }

    public void setEndAt(LocalDateTime endAt) {
        this.endAt = endAt;
    }

    public Integer getDuration() {
        return duration;
    }

    public void setDuration(Integer duration) {
        this.duration = duration;
    }

    public Boolean getAllowEarlySubmit() {
        return allowEarlySubmit;
    }

    public void setAllowEarlySubmit(Boolean allowEarlySubmit) {
        this.allowEarlySubmit = allowEarlySubmit;
    }

    public Boolean getProctorEnabled() {
        return proctorEnabled;
    }

    public void setProctorEnabled(Boolean proctorEnabled) {
        this.proctorEnabled = proctorEnabled;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getScorePublished() {
        return scorePublished;
    }

    public void setScorePublished(Boolean scorePublished) {
        this.scorePublished = scorePublished;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<Long> getClassIds() {
        return classIds;
    }

    public void setClassIds(List<Long> classIds) {
        this.classIds = classIds;
    }

    public List<String> getClassNames() {
        return classNames;
    }

    public void setClassNames(List<String> classNames) {
        this.classNames = classNames;
    }

    public Integer getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(Integer totalScore) {
        this.totalScore = totalScore;
    }

    public Integer getQuestionCount() {
        return questionCount;
    }

    public void setQuestionCount(Integer questionCount) {
        this.questionCount = questionCount;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public void setSessionId(Long sessionId) {
        this.sessionId = sessionId;
    }

    public String getSessionStatus() {
        return sessionStatus;
    }

    public void setSessionStatus(String sessionStatus) {
        this.sessionStatus = sessionStatus;
    }

    public LocalDateTime getSessionStartedAt() {
        return sessionStartedAt;
    }

    public void setSessionStartedAt(LocalDateTime sessionStartedAt) {
        this.sessionStartedAt = sessionStartedAt;
    }

    public LocalDateTime getSessionDeadlineAt() {
        return sessionDeadlineAt;
    }

    public void setSessionDeadlineAt(LocalDateTime sessionDeadlineAt) {
        this.sessionDeadlineAt = sessionDeadlineAt;
    }
}
