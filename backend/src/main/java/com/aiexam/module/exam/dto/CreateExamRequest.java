package com.aiexam.module.exam.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 表 6-2：POST /api/exams 创建考试计划。 */
public class CreateExamRequest {

    @NotNull(message = "试卷不能为空")
    private Long paperId;

    @NotBlank(message = "考试标题不能为空")
    private String title;

    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startAt;

    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endAt;

    /** 作答时长（分钟），与考试窗口分离 */
    @NotNull(message = "作答时长不能为空")
    private Integer duration;

    private Boolean allowEarlySubmit = true;

    private Boolean proctorEnabled = false;

    /** 参考班级 */
    @NotEmpty(message = "至少选择一个参考班级")
    private List<Long> classIds = new ArrayList<>();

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

    public List<Long> getClassIds() {
        return classIds;
    }

    public void setClassIds(List<Long> classIds) {
        this.classIds = classIds;
    }
}
