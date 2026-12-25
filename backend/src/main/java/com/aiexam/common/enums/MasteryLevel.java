package com.aiexam.common.enums;

/**
 * 掌握度分级（第五章 5. 学情诊断）：
 * 已掌握（八十以上）、基本掌握（六十至八十）、薄弱（四十至六十）、未掌握（四十以下）。
 */
public enum MasteryLevel {

    MASTERED("已掌握"),
    BASIC("基本掌握"),
    WEAK("薄弱"),
    NOT_MASTERED("未掌握");

    private final String label;

    MasteryLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static MasteryLevel ofScore(double mastery) {
        if (mastery >= 80) {
            return MASTERED;
        }
        if (mastery >= 60) {
            return BASIC;
        }
        if (mastery >= 40) {
            return WEAK;
        }
        return NOT_MASTERED;
    }
}
