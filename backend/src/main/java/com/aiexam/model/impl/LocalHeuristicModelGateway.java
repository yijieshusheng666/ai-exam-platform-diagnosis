package com.aiexam.model.impl;

import com.aiexam.model.ModelGateway;
import com.aiexam.model.ModelSchemaValidator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地启发式实现（非大模型）。
 *
 * 用途：在没有外部大模型服务时保证「机器建议 + 人工确认」流程可运行、可演示。
 * 判定方式为确定性的关键词重合度计算，不引入随机因素；
 * 模型建议只作为参考，最终分数以教师确认为准。
 *
 * 配置 aiexam.model.provider=remote 可切换为真实大模型；
 * 配置 aiexam.model.provider=none 则完全关闭模型（对应 AC-19 降级）。
 */
@Component
@ConditionalOnProperty(name = "aiexam.model.provider", havingValue = "local", matchIfMissing = true)
public class LocalHeuristicModelGateway implements ModelGateway {

    /** 命中阈值：要点关键词重合度达到该比例判为命中。 */
    private static final double HIT_THRESHOLD = 0.5;

    /** 归一化时剔除的空白与标点。 */
    private static final Pattern NOISE = Pattern.compile("[\\s\\u3000,，。；;：:、！!？?（）()【】\\[\\]\"'“”‘’]+");
    /** 连续中文、连续字母数字、单个其他符号（数学符号等）。 */
    private static final Pattern TOKEN = Pattern.compile(
            "[\\u4e00-\\u9fa5]+|[A-Za-z0-9]+|[^\\u4e00-\\u9fa5A-Za-z0-9]");

    @Override
    public String providerName() {
        return "local-heuristic";
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public ScoringSuggestion suggestScore(ScoringInput input) {
        ScoringSuggestion out = new ScoringSuggestion();
        if (input == null || input.scoringPoints == null || input.scoringPoints.isEmpty()) {
            out.schemaValid = false;
            out.failureReason = "缺少评分要点";
            return out;
        }
        String student = normalize(input.studentAnswer);

        double total = 0;
        for (ScoringInput.Point point : input.scoringPoints) {
            ScoringSuggestion.PointHit hit = new ScoringSuggestion.PointHit();
            hit.point = point.point;

            Set<String> tokens = tokens(point.point);
            List<String> matched = new ArrayList<>();
            for (String t : tokens) {
                if (student.contains(t)) {
                    matched.add(t);
                }
            }
            double ratio = tokens.isEmpty() ? 0 : (double) matched.size() / tokens.size();
            hit.hit = ratio >= HIT_THRESHOLD;
            hit.suggestScore = BigDecimal.valueOf(point.score * ratio)
                    .setScale(2, RoundingMode.HALF_UP).doubleValue();
            hit.reason = hit.hit
                    ? "学生答案包含要点关键词：" + String.join("、", matched)
                    : (matched.isEmpty()
                    ? "学生答案中未出现该要点的关键表述"
                    : "仅部分覆盖要点关键词：" + String.join("、", matched));
            total += hit.suggestScore;
            out.hits.add(hit);
        }
        out.totalSuggestScore = BigDecimal.valueOf(total)
                .setScale(2, RoundingMode.HALF_UP).doubleValue();
        out.schemaValid = ModelSchemaValidator.validateScoring(input, out);
        if (!out.schemaValid) {
            out.failureReason = "输出结构未通过 Schema 校验";
        }
        return out;
    }

    @Override
    public String attributeError(AttributionInput input) {
        if (input == null) {
            return null;
        }
        String kp = input.kpName == null || input.kpName.isBlank() ? "该知识点" : input.kpName;
        String text = switch (input.errorType == null ? "WRONG" : input.errorType) {
            case "UNANSWERED" -> "本题未作答，" + kp + "的运用能力尚无法判断。";
            case "PARTIAL" -> "答案不完整，对" + kp + "的理解仅停留在部分层面。";
            case "BLANK_MISMATCH" -> "表述与标准答案不一致，" + kp + "的准确表达仍需加强。";
            default -> "答案与标准答案不符，" + kp + "的基本概念或方法尚未掌握。";
        };
        return ModelSchemaValidator.clampAttribution(text);
    }

    /** 归一化：去空白与标点、全角转半角、统一小写。 */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String s = NOISE.matcher(text).replaceAll("");
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c >= '\uFF01' && c <= '\uFF5E') {
                sb.append((char) (c - 0xFEE0));
            } else if (c == '\u3000') {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase();
    }

    /**
     * 提取要点关键词：中文按二元组切分，字母数字与数学符号整体保留。
     * 二元组可提高短要点的召回，且对表述顺序不敏感。
     */
    private Set<String> tokens(String text) {
        Set<String> set = new LinkedHashSet<>();
        String normalized = normalize(text);
        Matcher m = TOKEN.matcher(normalized);
        while (m.find()) {
            String t = m.group();
            boolean chinese = t.charAt(0) >= '\u4e00' && t.charAt(0) <= '\u9fa5';
            if (chinese && t.length() >= 2) {
                for (int i = 0; i + 2 <= t.length(); i++) {
                    set.add(t.substring(i, i + 2));
                }
            } else {
                set.add(t);
            }
        }
        return set;
    }
}
