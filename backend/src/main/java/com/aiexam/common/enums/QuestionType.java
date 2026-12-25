package com.aiexam.common.enums;

/** 题型：单选、多选、判断、填空、简答（FR-01-02）。 */
public enum QuestionType {

    SINGLE("单选题"),
    MULTI("多选题"),
    JUDGE("判断题"),
    BLANK("填空题"),
    SHORT("简答题");

    private final String label;

    QuestionType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static QuestionType of(String value) {
        for (QuestionType t : values()) {
            if (t.name().equalsIgnoreCase(value)) {
                return t;
            }
        }
        throw new IllegalArgumentException("未知题型: " + value);
    }

    /** 客观题：交卷后即时判分。 */
    public boolean isObjective() {
        return this != SHORT;
    }

    /** 主观题：机器建议 + 人工确认。 */
    public boolean isSubjective() {
        return this == SHORT;
    }

    /** 是否带选项。 */
    public boolean hasOptions() {
        return this == SINGLE || this == MULTI || this == JUDGE;
    }

    /** 是否必须由教师录入选项（判断题的 T/F 选项由系统提供，可省略）。 */
    public boolean requiresOptions() {
        return this == SINGLE || this == MULTI;
    }
}
