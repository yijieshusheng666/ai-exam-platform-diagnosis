package com.aiexam.common.enums;

/**
 * 诊断置信度。
 * 置信度取决于该知识点下的有效作答数量与题目难度覆盖情况：
 * 作答题目少于三道或仅覆盖单一难度时，置信度标为低，报告中明确提示结论仅供参考。
 */
public enum Confidence {

    HIGH("高"),
    MEDIUM("中"),
    LOW("低");

    private final String label;

    Confidence(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** 判定规则：有效作答题数与覆盖难度档数。 */
    public static Confidence judge(int questionCount, int difficultyCoverage) {
        if (questionCount < 3 || difficultyCoverage <= 1) {
            return LOW;
        }
        if (questionCount >= 6 && difficultyCoverage >= 3) {
            return HIGH;
        }
        return MEDIUM;
    }
}
