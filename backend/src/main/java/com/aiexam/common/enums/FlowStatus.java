package com.aiexam.common.enums;

/**
 * 测评主流程状态（表 4-1）。
 * 题目与试卷各自使用其中子集，枚举值与文档保持一致。
 */
public enum FlowStatus {

    /** 建题：录入或导入题目 */
    DRAFT,
    /** 审题：提交审核 */
    PENDING_REVIEW,
    /** 组卷：约束满足、试卷定稿 */
    PAPER_READY,
    /** 发布：考试窗口与参考班级确定 */
    PUBLISHED,
    /** 作答：学生在窗口内开始 */
    IN_PROGRESS,
    /** 阅卷：客观题自动完成、主观题全部确认 */
    GRADING,
    /** 诊断：生成知识点掌握度与报告 */
    DIAGNOSED,
    /** 归档：成绩锁定、可导出 */
    ARCHIVED;

    public static FlowStatus of(String value) {
        for (FlowStatus s : values()) {
            if (s.name().equalsIgnoreCase(value)) {
                return s;
            }
        }
        throw new IllegalArgumentException("未知状态: " + value);
    }
}
