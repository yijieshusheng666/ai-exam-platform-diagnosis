package com.aiexam.module.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

/** 考试表（表 6-1）。 */
@TableName("exam")
public class Exam {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long paperId;
    private String title;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    /** 作答时长（分钟），与考试窗口分离 */
    private Integer duration;
    private Boolean allowEarlySubmit;
    private Boolean proctorEnabled;
    /** PUBLISHED / IN_PROGRESS / GRADING / DIAGNOSED / ARCHIVED */
    private String status;
    /** 成绩是否已确认发布（发布前学生不可见） */
    private Boolean scorePublished;
    private Long creatorId;
    private LocalDateTime createdAt;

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
}
