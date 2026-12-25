package com.aiexam.module.grading.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 客观题判分引擎（FR-04-01）。
 *
 * 判分规则可配置，不同题型的给分方式不写死在代码中：
 * 规则来自 grading_rule 表，单题可通过 grading_rule_override 覆盖。
 *
 * 多选默认采用「少选得部分分、错选不得分」：
 *   - 全部选对且无错选：满分
 *   - 少选（选中项均为正确项但未选全）：按选中正确项占全部正确项的比例给分
 *   - 错选（含任一错误选项）：0 分
 *
 * 填空题支持多个等价答案与模糊匹配（忽略空格、全半角差异），
 * 匹配失败时进入人工复核队列。
 */
public final class GradingEngine {

    private GradingEngine() {
    }

    /** 判分结果。 */
    public static class Outcome {
        /** 得分 */
        public BigDecimal score = BigDecimal.ZERO;
        /** 是否需要人工复核 */
        public boolean needsManual;
        /** 错误类型：NONE / UNANSWERED / WRONG / PARTIAL / BLANK_MISMATCH */
        public String errorType = "NONE";
        /** 说明 */
        public String remark;

        public static Outcome of(BigDecimal score, String errorType, String remark) {
            Outcome o = new Outcome();
            o.score = score.setScale(2, RoundingMode.HALF_UP);
            o.errorType = errorType;
            o.remark = remark;
            return o;
        }
    }

    /**
     * 客观题判分。
     *
     * @param type          题型
     * @param standardJson  标准答案 JSON
     * @param studentJson   学生答案 JSON（可能为 null）
     * @param fullScore     该题满分
     * @param rules         生效的判分规则（已合并单题覆盖）
     */
    public static Outcome grade(String type, String standardJson, String studentJson,
                                BigDecimal fullScore, Map<String, String> rules) {
        if (studentJson == null || studentJson.isBlank() || "null".equals(studentJson)) {
            // 未答题目按零分计
            return Outcome.of(BigDecimal.ZERO, "UNANSWERED", "未作答");
        }
        return switch (type) {
            case "SINGLE" -> gradeSingle(standardJson, studentJson, fullScore);
            case "JUDGE" -> gradeJudge(standardJson, studentJson, fullScore);
            case "MULTI" -> gradeMulti(standardJson, studentJson, fullScore, rules);
            case "BLANK" -> gradeBlank(standardJson, studentJson, fullScore, rules);
            default -> {
                Outcome o = Outcome.of(BigDecimal.ZERO, "NONE", "主观题不走自动判分");
                o.needsManual = true;
                yield o;
            }
        };
    }

    private static Outcome gradeSingle(String standardJson, String studentJson, BigDecimal fullScore) {
        String std = firstString(standardJson);
        String stu = firstString(studentJson);
        if (std == null) {
            Outcome o = Outcome.of(BigDecimal.ZERO, "NONE", "标准答案缺失");
            o.needsManual = true;
            return o;
        }
        if (std.equalsIgnoreCase(trim(stu))) {
            return Outcome.of(fullScore, "NONE", "答案正确");
        }
        return Outcome.of(BigDecimal.ZERO, "WRONG", "答案错误");
    }

    private static Outcome gradeJudge(String standardJson, String studentJson, BigDecimal fullScore) {
        String std = normalizeJudge(firstString(standardJson));
        String stu = normalizeJudge(firstString(studentJson));
        if (std == null) {
            Outcome o = Outcome.of(BigDecimal.ZERO, "NONE", "标准答案缺失");
            o.needsManual = true;
            return o;
        }
        if (stu != null && std.equals(stu)) {
            return Outcome.of(fullScore, "NONE", "答案正确");
        }
        return Outcome.of(BigDecimal.ZERO, "WRONG", "答案错误");
    }

    /** 多选：少选得部分分、错选不得分。 */
    private static Outcome gradeMulti(String standardJson, String studentJson,
                                      BigDecimal fullScore, Map<String, String> rules) {
        Set<String> std = upperSet(parseArray(standardJson));
        Set<String> stu = upperSet(parseArray(studentJson));
        if (std.isEmpty()) {
            Outcome o = Outcome.of(BigDecimal.ZERO, "NONE", "标准答案缺失");
            o.needsManual = true;
            return o;
        }
        if (stu.isEmpty()) {
            return Outcome.of(BigDecimal.ZERO, "UNANSWERED", "未作答");
        }

        boolean partialEnabled = bool(rules, "partial_enabled", true);
        String partialMode = str(rules, "partial_mode", "PROPORTIONAL");
        BigDecimal wrongSelectionScore = decimal(rules, "wrong_selection_score", BigDecimal.ZERO);

        boolean hasWrong = false;
        int correctSelected = 0;
        for (String s : stu) {
            if (std.contains(s)) {
                correctSelected++;
            } else {
                hasWrong = true;
            }
        }

        if (hasWrong) {
            // 错选不得分
            return Outcome.of(wrongSelectionScore, "WRONG", "存在错选");
        }
        if (correctSelected == std.size()) {
            return Outcome.of(fullScore, "NONE", "答案正确");
        }
        if (!partialEnabled) {
            return Outcome.of(BigDecimal.ZERO, "PARTIAL", "少选且未启用部分分");
        }
        // 少选得部分分
        BigDecimal ratio = switch (partialMode) {
            case "HALF" -> BigDecimal.valueOf(0.5);
            case "NONE" -> BigDecimal.ZERO;
            default -> BigDecimal.valueOf(correctSelected)
                    .divide(BigDecimal.valueOf(std.size()), 6, RoundingMode.HALF_UP);
        };
        BigDecimal score = fullScore.multiply(ratio).setScale(2, RoundingMode.HALF_UP);
        return Outcome.of(score, "PARTIAL",
                "少选：选中 " + correctSelected + " / " + std.size() + " 个正确项");
    }

    /** 填空：多个等价答案 + 模糊匹配；匹配失败进入人工复核队列。 */
    private static Outcome gradeBlank(String standardJson, String studentJson,
                                      BigDecimal fullScore, Map<String, String> rules) {
        List<String> std = parseArray(standardJson);
        if (std.isEmpty()) {
            String single = firstString(standardJson);
            if (single != null) {
                std = List.of(single);
            }
        }
        if (std.isEmpty()) {
            Outcome o = Outcome.of(BigDecimal.ZERO, "NONE", "标准答案缺失");
            o.needsManual = true;
            return o;
        }

        boolean ignoreSpace = bool(rules, "ignore_space", true);
        boolean ignoreWidth = bool(rules, "ignore_full_half_width", true);
        boolean caseSensitive = bool(rules, "case_sensitive", false);

        List<String> studentAnswers = parseArray(studentJson);
        if (studentAnswers.isEmpty()) {
            String single = firstString(studentJson);
            if (single != null && !single.isBlank()) {
                studentAnswers = List.of(single);
            }
        }
        if (studentAnswers.isEmpty()) {
            return Outcome.of(BigDecimal.ZERO, "UNANSWERED", "未作答");
        }

        for (String candidate : studentAnswers) {
            for (String standard : std) {
                if (matches(candidate, standard, ignoreSpace, ignoreWidth, caseSensitive)) {
                    return Outcome.of(fullScore, "NONE", "答案正确");
                }
            }
        }

        // 匹配失败时进入人工复核队列
        Outcome o = Outcome.of(BigDecimal.ZERO, "BLANK_MISMATCH", "填空答案未匹配，转人工复核");
        o.needsManual = true;
        return o;
    }

    static boolean matches(String student, String standard, boolean ignoreSpace,
                           boolean ignoreWidth, boolean caseSensitive) {
        if (student == null || standard == null) {
            return false;
        }
        String a = student;
        String b = standard;
        if (ignoreWidth) {
            a = toHalfWidth(a);
            b = toHalfWidth(b);
        }
        if (ignoreSpace) {
            a = a.replaceAll("[\\s\\u3000]", "");
            b = b.replaceAll("[\\s\\u3000]", "");
        }
        if (!caseSensitive) {
            a = a.toLowerCase();
            b = b.toLowerCase();
        }
        return a.equals(b);
    }

    /** 全角转半角。 */
    static String toHalfWidth(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            if (c == '\u3000') {
                sb.append(' ');
            } else if (c >= '\uFF01' && c <= '\uFF5E') {
                sb.append((char) (c - 0xFEE0));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String normalizeJudge(String v) {
        if (v == null) {
            return null;
        }
        String s = trim(v).toUpperCase();
        if (s.equals("T") || s.equals("TRUE") || s.equals("正确") || s.equals("对") || s.equals("1")) {
            return "T";
        }
        if (s.equals("F") || s.equals("FALSE") || s.equals("错误") || s.equals("错") || s.equals("0")) {
            return "F";
        }
        return s;
    }

    private static String trim(String v) {
        return v == null ? null : v.trim();
    }

    private static String firstString(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        String s = json.trim();
        if (s.startsWith("[")) {
            List<String> list = parseArray(s);
            return list.isEmpty() ? null : list.get(0);
        }
        if (s.startsWith("\"")) {
            return unquote(s);
        }
        return s;
    }

    private static String unquote(String s) {
        try {
            return com.aiexam.common.JsonUtils.toObj(s, String.class);
        } catch (Exception e) {
            return s.replace("\"", "");
        }
    }

    /** 解析 JSON 数组为字符串列表；非数组时返回空列表。 */
    static List<String> parseArray(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        String s = json.trim();
        if (!s.startsWith("[")) {
            return Collections.emptyList();
        }
        try {
            List<Object> raw = com.aiexam.common.JsonUtils.toObj(s, List.class);
            List<String> out = new ArrayList<>();
            for (Object o : raw) {
                if (o != null) {
                    out.add(String.valueOf(o));
                }
            }
            return out;
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    private static Set<String> upperSet(List<String> list) {
        Set<String> set = new LinkedHashSet<>();
        for (String s : list) {
            if (s != null && !s.isBlank()) {
                set.add(s.trim().toUpperCase());
            }
        }
        return set;
    }

    private static boolean bool(Map<String, String> rules, String key, boolean def) {
        String v = rules == null ? null : rules.get(key);
        return v == null ? def : Boolean.parseBoolean(v);
    }

    private static String str(Map<String, String> rules, String key, String def) {
        String v = rules == null ? null : rules.get(key);
        return v == null ? def : v;
    }

    private static BigDecimal decimal(Map<String, String> rules, String key, BigDecimal def) {
        String v = rules == null ? null : rules.get(key);
        if (v == null) {
            return def;
        }
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
