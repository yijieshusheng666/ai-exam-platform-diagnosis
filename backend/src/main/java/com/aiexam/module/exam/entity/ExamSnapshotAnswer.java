package com.aiexam.module.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** 试卷快照-标准答案（与题目内容分离存储，作答接口不返回）。 */
@TableName("exam_snapshot_answer")
public class ExamSnapshotAnswer {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long examId;
    private Long questionId;
    /** JSON：标准答案 */
    private String answer;
    /** JSON：评分要点 */
    private String scoringPoints;
    private String analysis;
    /** JSON：单题判分规则覆盖 */
    private String gradingRuleOverride;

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

    public Long getQuestionId() {
        return questionId;
    }

    public void setQuestionId(Long questionId) {
        this.questionId = questionId;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public String getScoringPoints() {
        return scoringPoints;
    }

    public void setScoringPoints(String scoringPoints) {
        this.scoringPoints = scoringPoints;
    }

    public String getAnalysis() {
        return analysis;
    }

    public void setAnalysis(String analysis) {
        this.analysis = analysis;
    }

    public String getGradingRuleOverride() {
        return gradingRuleOverride;
    }

    public void setGradingRuleOverride(String gradingRuleOverride) {
        this.gradingRuleOverride = gradingRuleOverride;
    }
}
