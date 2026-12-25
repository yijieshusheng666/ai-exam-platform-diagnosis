package com.aiexam.common.enums;

/**
 * 五类人工角色（表 2-1）。AI 诊断引擎为系统角色，不作为登录角色。
 */
public enum Role {

    STUDENT("学生"),
    TEACHER("教师"),
    RESEARCH_LEADER("教研组长"),
    ACADEMIC_ADMIN("教务管理员"),
    SYS_ADMIN("系统管理员");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static Role of(String value) {
        for (Role r : values()) {
            if (r.name().equalsIgnoreCase(value)) {
                return r;
            }
        }
        throw new IllegalArgumentException("未知角色: " + value);
    }

    /** 教师及以上：教师、教研组长、教务管理员、系统管理员。 */
    public boolean isTeacherOrAbove() {
        return this != STUDENT;
    }

    /** 教研组长及以上（教研组长、教务、系统管理员）。 */
    public boolean isLeaderOrAbove() {
        return this == RESEARCH_LEADER || this == ACADEMIC_ADMIN || this == SYS_ADMIN;
    }

    /** 管理侧角色。 */
    public boolean isAdminSide() {
        return this == ACADEMIC_ADMIN || this == SYS_ADMIN;
    }
}
