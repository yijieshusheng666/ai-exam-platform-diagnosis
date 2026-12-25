package com.aiexam.common.enums;

/** 分层练习三层（第五章 6. 错题与分层练习）。 */
public enum PracticeLayer {

    /** 薄弱与未掌握知识点较多，练基础题 */
    CONSOLIDATE("巩固层", 2),
    /** 基本掌握为主，练中等题 */
    IMPROVE("提升层", 3),
    /** 已掌握为主，练较难题 */
    EXTEND("拓展层", 4);

    private final String label;
    /** 该层练习题的目标难度档。 */
    private final int targetDifficulty;

    PracticeLayer(String label, int targetDifficulty) {
        this.label = label;
        this.targetDifficulty = targetDifficulty;
    }

    public String getLabel() {
        return label;
    }

    public int getTargetDifficulty() {
        return targetDifficulty;
    }
}
