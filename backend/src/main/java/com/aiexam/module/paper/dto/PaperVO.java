package com.aiexam.module.paper.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** 试卷详情视图。 */
public class PaperVO {

    private Long id;
    private String title;
    private Long subjectId;
    private String subjectName;
    private Integer totalScore;
    private String status;
    private Long creatorId;
    private String creatorName;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private PaperConstraint constraints;
    private List<Item> questions = new ArrayList<>();
    /** 完整性检查结果（发布前必须通过） */
    private IntegrityCheck integrity;

    public static class Item {
        private Long questionId;
        private Integer seq;
        private Integer score;
        private String type;
        private String typeLabel;
        private Boolean locked;
        private Integer difficulty;
        private String difficultyLabel;
        private String stem;
        private List<com.aiexam.module.question.dto.QuestionSaveRequest.Option> options;
        private Object answer;
        private String analysis;
        private List<com.aiexam.module.question.dto.QuestionSaveRequest.ScoringPoint> scoringPoints;
        private Long primaryKpId;
        private String primaryKpName;
        private BigDecimal discrimination;
        private Integer usageCount;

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

        public Boolean getLocked() {
            return locked;
        }

        public void setLocked(Boolean locked) {
            this.locked = locked;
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

        public String getStem() {
            return stem;
        }

        public void setStem(String stem) {
            this.stem = stem;
        }

        public List<com.aiexam.module.question.dto.QuestionSaveRequest.Option> getOptions() {
            return options;
        }

        public void setOptions(List<com.aiexam.module.question.dto.QuestionSaveRequest.Option> options) {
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

        public List<com.aiexam.module.question.dto.QuestionSaveRequest.ScoringPoint> getScoringPoints() {
            return scoringPoints;
        }

        public void setScoringPoints(
                List<com.aiexam.module.question.dto.QuestionSaveRequest.ScoringPoint> scoringPoints) {
            this.scoringPoints = scoringPoints;
        }

        public Long getPrimaryKpId() {
            return primaryKpId;
        }

        public void setPrimaryKpId(Long primaryKpId) {
            this.primaryKpId = primaryKpId;
        }

        public String getPrimaryKpName() {
            return primaryKpName;
        }

        public void setPrimaryKpName(String primaryKpName) {
            this.primaryKpName = primaryKpName;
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
    }

    /** 发布前完整性检查（第四章（二）：检查不通过不允许发布）。 */
    public static class IntegrityCheck {
        private boolean passed;
        private List<String> problems = new ArrayList<>();

        public boolean isPassed() {
            return passed;
        }

        public void setPassed(boolean passed) {
            this.passed = passed;
        }

        public List<String> getProblems() {
            return problems;
        }

        public void setProblems(List<String> problems) {
            this.problems = problems;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Long subjectId) {
        this.subjectId = subjectId;
    }

    public String getSubjectName() {
        return subjectName;
    }

    public void setSubjectName(String subjectName) {
        this.subjectName = subjectName;
    }

    public Integer getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(Integer totalScore) {
        this.totalScore = totalScore;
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

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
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

    public PaperConstraint getConstraints() {
        return constraints;
    }

    public void setConstraints(PaperConstraint constraints) {
        this.constraints = constraints;
    }

    public List<Item> getQuestions() {
        return questions;
    }

    public void setQuestions(List<Item> questions) {
        this.questions = questions;
    }

    public IntegrityCheck getIntegrity() {
        return integrity;
    }

    public void setIntegrity(IntegrityCheck integrity) {
        this.integrity = integrity;
    }
}
