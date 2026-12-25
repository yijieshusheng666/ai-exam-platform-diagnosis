package com.aiexam.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 模型输出 Schema 校验。
 * 评分建议的输出结构必须通过 Schema 校验，校验失败则该题转为纯人工评分，
 * 并标注「辅助评分未完成」。
 */
public final class ModelSchemaValidator {

    /** 归因描述长度上限（八十字）。 */
    public static final int ATTRIBUTION_MAX_LENGTH = 80;

    private ModelSchemaValidator() {
    }

    /** 校验评分建议：要点数量必须与输入一致，分数不得为负且不得超过该要点分值。 */
    public static boolean validateScoring(ModelGateway.ScoringInput input,
                                          ModelGateway.ScoringSuggestion output) {
        if (output == null || output.hits == null) {
            return false;
        }
        if (input.scoringPoints == null || input.scoringPoints.isEmpty()) {
            return false;
        }
        if (output.hits.size() != input.scoringPoints.size()) {
            return false;
        }
        double total = 0;
        for (int i = 0; i < output.hits.size(); i++) {
            ModelGateway.ScoringSuggestion.PointHit hit = output.hits.get(i);
            ModelGateway.ScoringInput.Point point = input.scoringPoints.get(i);
            if (hit.point == null || hit.point.isBlank()) {
                return false;
            }
            if (hit.suggestScore < 0 || hit.suggestScore > point.score + 1e-6) {
                return false;
            }
            if (hit.reason == null || hit.reason.isBlank()) {
                return false;
            }
            total += hit.suggestScore;
        }
        if (Math.abs(total - output.totalSuggestScore) > 0.01) {
            return false;
        }
        return true;
    }

    /** 校验归因描述：非空且不超过八十字。 */
    public static boolean validateAttribution(String text) {
        return text != null && !text.isBlank() && text.length() <= ATTRIBUTION_MAX_LENGTH;
    }

    /** 截断归因描述到八十字以内。 */
    public static String clampAttribution(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.length() <= ATTRIBUTION_MAX_LENGTH) {
            return t;
        }
        return t.substring(0, ATTRIBUTION_MAX_LENGTH);
    }

    /** 要点比对表条目（供持久化与前端展示）。 */
    public static class PointHitView {
        public String point;
        public boolean hit;
        public double suggestScore;
        public String reason;

        public PointHitView() {
        }

        public PointHitView(String point, boolean hit, double suggestScore, String reason) {
            this.point = point;
            this.hit = hit;
            this.suggestScore = suggestScore;
            this.reason = reason;
        }

        public static List<PointHitView> from(ModelGateway.ScoringSuggestion suggestion) {
            List<PointHitView> list = new ArrayList<>();
            if (suggestion == null || suggestion.hits == null) {
                return list;
            }
            for (ModelGateway.ScoringSuggestion.PointHit h : suggestion.hits) {
                list.add(new PointHitView(h.point, h.hit, h.suggestScore, h.reason));
            }
            return list;
        }
    }
}
