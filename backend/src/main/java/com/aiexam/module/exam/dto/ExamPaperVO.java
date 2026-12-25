package com.aiexam.module.exam.dto;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 作答试卷视图（表 6-2：GET /api/exams/{id}/paper 获取作答试卷，含快照）。
 * 试卷快照与标准答案分离存储，作答接口不返回答案字段。
 */
public class ExamPaperVO {

    private Long examId;
    private String title;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private Integer duration;
    private Boolean allowEarlySubmit;
    private Boolean proctorEnabled;
    private Integer totalScore;

    /** 考试未开始时为 false，此时不返回题目内容，仅返回基本信息（AC-20） */
    private boolean contentAvailable;
    private String unavailableReason;

    private Long sessionId;
    private LocalDateTime startedAt;
    private LocalDateTime deadlineAt;
    private String sessionStatus;
    /** 服务端当前时间，供客户端校正倒计时 */
    private LocalDateTime serverTime;
    private Long remainingSeconds;

    private List<QuestionItem> questions = new ArrayList<>();

    public static class QuestionItem {
        private Long questionId;
        private Integer seq;
        private Integer score;
        private String type;
        private String typeLabel;
        private String stem;
        private Integer difficulty;
        /** 选项已按本场考试随机化后的顺序返回，key 为显示标识 */
        private List<Option> options = new ArrayList<>();

        public static class Option {
            /** 显示标识（A/B/C…，按本场随机化后的位置） */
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

        public Long getQuestionId() {
            return questionId;
        }

        public void setQuestionId(Long questionId) {
            this.questionId = questionId;
        }

        public Integer getSeq() {
            return seq;
        }

        public void setSeq(Integer seq) {
            this.seq = seq;
        }

        public Integer getScore() {
            return score;
        }

        public void setScore(Integer score) {
            this.score = score;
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

        public Integer getDifficulty() {
            return difficulty;
        }

        public void setDifficulty(Integer difficulty) {
            this.difficulty = difficulty;
        }

        public List<Option> getOptions() {
            return options;
        }

        public void setOptions(List<Option> options) {
            this.options = options;
        }
    }

    public Long getExamId() {
        return examId;
    }

    public void setExamId(Long examId) {
        this.examId = examId;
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

    public Integer getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(Integer totalScore) {
        this.totalScore = totalScore;
    }

    public boolean isContentAvailable() {
        return contentAvailable;
    }

    public void setContentAvailable(boolean contentAvailable) {
        this.contentAvailable = contentAvailable;
    }

    public String getUnavailableReason() {
        return unavailableReason;
    }

    public void setUnavailableReason(String unavailableReason) {
        this.unavailableReason = unavailableReason;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public void setSessionId(Long sessionId) {
        this.sessionId = sessionId;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(LocalDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public String getSessionStatus() {
        return sessionStatus;
    }

    public void setSessionStatus(String sessionStatus) {
        this.sessionStatus = sessionStatus;
    }

    public LocalDateTime getServerTime() {
        return serverTime;
    }

    public void setServerTime(LocalDateTime serverTime) {
        this.serverTime = serverTime;
    }

    public Long getRemainingSeconds() {
        return remainingSeconds;
    }

    public void setRemainingSeconds(Long remainingSeconds) {
        this.remainingSeconds = remainingSeconds;
    }

    public List<QuestionItem> getQuestions() {
        return questions;
    }

    public void setQuestions(List<QuestionItem> questions) {
        this.questions = questions;
    }
}
