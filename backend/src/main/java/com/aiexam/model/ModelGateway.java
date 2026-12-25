package com.aiexam.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型调用统一适配层（第六章（四）模型调用约定）。
 * 模型用于两处：主观题评分建议与错误归因描述。
 * 便于替换供应商：实现本接口即可接入新的大模型服务。
 */
public interface ModelGateway {

    /** 供应商标识。 */
    String providerName();

    /** 当前是否可用。 */
    boolean available();

    /**
     * 主观题评分建议。
     * 输入为题干、标准答案、评分要点、学生答案；
     * 输出为逐要点命中判断与建议分数。
     */
    ScoringSuggestion suggestScore(ScoringInput input);

    /**
     * 错误归因描述。
     * 输入为错题题干、正确答案、学生答案、知识点；
     * 输出为一段不超过八十字的原因描述。
     * 调用失败时返回 null，报告正常生成，归因段落显示为空。
     */
    String attributeError(AttributionInput input);

    // ------------------------------------------------------------------

    /** 评分建议输入。 */
    class ScoringInput {
        public String stem;
        public String standardAnswer;
        public List<Point> scoringPoints = new ArrayList<>();
        public String studentAnswer;

        public static class Point {
            public String point;
            public int score;

            public Point() {
            }

            public Point(String point, int score) {
                this.point = point;
                this.score = score;
            }
        }
    }

    /** 评分建议输出。 */
    class ScoringSuggestion {
        /** 输出结构是否通过 Schema 校验；未通过则该题转为纯人工评分 */
        public boolean schemaValid;
        public List<PointHit> hits = new ArrayList<>();
        public double totalSuggestScore;
        /** 失败原因（模型不可用或校验失败时） */
        public String failureReason;

        public static class PointHit {
            public String point;
            public boolean hit;
            public double suggestScore;
            public String reason;
        }
    }

    /** 错误归因输入。 */
    class AttributionInput {
        public String stem;
        public String correctAnswer;
        public String studentAnswer;
        public String kpName;
        /** 错误类型：WRONG / PARTIAL / BLANK_MISMATCH / UNANSWERED */
        public String errorType;
    }
}
