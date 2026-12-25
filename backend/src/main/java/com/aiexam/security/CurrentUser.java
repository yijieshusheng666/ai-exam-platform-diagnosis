package com.aiexam.security;

import com.aiexam.common.enums.Role;

/**
 * 令牌载荷：含用户标识、角色与所属班级（第六章（二）鉴权）。
 * 数据范围在服务端依据令牌与资源归属双重校验，不信任前端传入的班级或学生标识。
 */
public class CurrentUser {

    private Long id;
    private String username;
    private String realName;
    private Role role;
    private Long schoolId;
    private Long gradeId;
    private Long classId;
    private Long subjectId;
    private String jti;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Long getSchoolId() {
        return schoolId;
    }

    public void setSchoolId(Long schoolId) {
        this.schoolId = schoolId;
    }

    public Long getGradeId() {
        return gradeId;
    }

    public void setGradeId(Long gradeId) {
        this.gradeId = gradeId;
    }

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public Long getSubjectId() {
        return subjectId;
    }

    public void setSubjectId(Long subjectId) {
        this.subjectId = subjectId;
    }

    public String getJti() {
        return jti;
    }

    public void setJti(String jti) {
        this.jti = jti;
    }

    public boolean isStudent() {
        return role == Role.STUDENT;
    }

    public boolean isTeacher() {
        return role == Role.TEACHER;
    }

    public boolean isResearchLeader() {
        return role == Role.RESEARCH_LEADER;
    }

    public boolean isAcademicAdmin() {
        return role == Role.ACADEMIC_ADMIN;
    }

    public boolean isSysAdmin() {
        return role == Role.SYS_ADMIN;
    }

    /** 管理侧角色：教务管理员与系统管理员。 */
    public boolean isAdminSide() {
        return role == Role.ACADEMIC_ADMIN || role == Role.SYS_ADMIN;
    }

    /** 教师及以上。 */
    public boolean isTeacherOrAbove() {
        return role != Role.STUDENT;
    }
}
