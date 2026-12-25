package com.aiexam.common.enums;

/** 难度五档：容易、较易、中等、较难、困难。 */
public enum Difficulty {

    EASY(1, "容易", 0.8),
    RELATIVELY_EASY(2, "较易", 0.9),
    MEDIUM(3, "中等", 1.0),
    RELATIVELY_HARD(4, "较难", 1.2),
    HARD(5, "困难", 1.4);

    private final int code;
    private final String label;
    /** 诊断加权系数：难度越高，答对所反映的掌握程度越高。 */
    private final double weight;

    Difficulty(int code, String label, double weight) {
        this.code = code;
        this.label = label;
        this.weight = weight;
    }

    public int getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public double getWeight() {
        return weight;
    }

    public static Difficulty of(int code) {
        for (Difficulty d : values()) {
            if (d.code == code) {
                return d;
            }
        }
        throw new IllegalArgumentException("难度取值需为 1-5，实际: " + code);
    }

    public static String labelOf(int code) {
        return of(code).getLabel();
    }

    public static double weightOf(int code) {
        return of(code).getWeight();
    }
}
