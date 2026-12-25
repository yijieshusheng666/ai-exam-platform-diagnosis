package com.aiexam.common.enums;

/** 题目状态：草稿、待审、已发布、已停用。只有已发布题目进入组卷池。 */
public enum QuestionStatus {

    DRAFT("草稿"),
    PENDING_REVIEW("待审"),
    PUBLISHED("已发布"),
    DISABLED("已停用");

    private final String label;

    QuestionStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
