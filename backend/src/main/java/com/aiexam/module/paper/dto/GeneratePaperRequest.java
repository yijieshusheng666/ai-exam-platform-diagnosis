package com.aiexam.module.paper.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.List;

/**
 * 表 6-2：POST /api/papers/generate 按约束自动组卷。
 * 若指定 paperId，则在已有试卷上重新求解（锁定题保持不变，其余题重新抽取）。
 */
public class GeneratePaperRequest {

    @NotBlank(message = "试卷标题不能为空")
    private String title;

    @NotNull(message = "学科不能为空")
    private Long subjectId;

    @NotNull(message = "组卷约束不能为空")
    private PaperConstraint constraints;

    /** 重新求解时传入：在此试卷上重解 */
    private Long paperId;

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

    public PaperConstraint getConstraints() {
        return constraints;
    }

    public void setConstraints(PaperConstraint constraints) {
        this.constraints = constraints;
    }

    public Long getPaperId() {
        return paperId;
    }

    public void setPaperId(Long paperId) {
        this.paperId = paperId;
    }

    /** 试卷微调条目。 */
    public static class AdjustItem {
        @NotNull(message = "题目 id 不能为空")
        private Long questionId;
        @NotNull(message = "题序不能为空")
        private Integer seq;
        @NotNull(message = "分值不能为空")
        private Integer score;
        private Boolean locked;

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

        public Boolean getLocked() {
            return locked;
        }

        public void setLocked(Boolean locked) {
            this.locked = locked;
        }
    }

    /** 表 6-2：PUT /api/papers/{id}/questions 试卷微调。 */
    public static class AdjustRequest {
        /** 调整后的完整题目清单（替换、增删、调序、调分值、锁定） */
        private List<AdjustItem> questions = new ArrayList<>();

        public List<AdjustItem> getQuestions() {
            return questions;
        }

        public void setQuestions(List<AdjustItem> questions) {
            this.questions = questions;
        }
    }
}
