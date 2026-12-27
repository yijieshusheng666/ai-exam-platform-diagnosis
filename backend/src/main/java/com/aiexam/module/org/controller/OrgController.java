package com.aiexam.module.org.controller;

import com.aiexam.common.ApiResponse;
import com.aiexam.common.enums.Role;
import com.aiexam.module.org.entity.AuditLog;
import com.aiexam.module.org.entity.ClassInfo;
import com.aiexam.module.org.entity.Subject;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.entity.TeachingAssignment;
import com.aiexam.module.org.service.OrgService;
import com.aiexam.security.RequireRole;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 组织与账号接口（FR-07-01）与操作审计接口（FR-07-02）。
 * 权限依据表 2-2「账号与组织」行：仅系统管理员写。
 */
@RestController
@RequestMapping("/api")
public class OrgController {

    private final OrgService orgService;

    public OrgController(OrgService orgService) {
        this.orgService = orgService;
    }

    public static class CreateUserRequest {
        private SysUser user;
        private String password;

        public SysUser getUser() {
            return user;
        }

        public void setUser(SysUser user) {
            this.user = user;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class ResetPasswordRequest {
        private String password;

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    /** 组织结构树（学校 / 年级 / 班级）与学科。 */
    @GetMapping("/organizations/tree")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<Map<String, Object>> tree() {
        return ApiResponse.ok(orgService.organizationTree());
    }

    @GetMapping("/organizations/subjects")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN, Role.STUDENT})
    public ApiResponse<List<Subject>> subjects() {
        return ApiResponse.ok(orgService.subjects());
    }

    @GetMapping("/organizations/classes")
    @RequireRole({Role.TEACHER, Role.RESEARCH_LEADER, Role.ACADEMIC_ADMIN, Role.SYS_ADMIN})
    public ApiResponse<List<ClassInfo>> classes(@RequestParam(required = false) Long gradeId) {
        return ApiResponse.ok(orgService.classes(gradeId));
    }

    @PostMapping("/organizations/classes")
    @RequireRole({Role.SYS_ADMIN})
    public ApiResponse<ClassInfo> createClass(@RequestBody ClassInfo input) {
        return ApiResponse.ok(orgService.createClass(input));
    }

    @GetMapping("/users")
    @RequireRole({Role.SYS_ADMIN, Role.ACADEMIC_ADMIN, Role.RESEARCH_LEADER, Role.TEACHER})
    public ApiResponse<Page<SysUser>> users(@RequestParam(defaultValue = "1") int pageNo,
                                            @RequestParam(defaultValue = "20") int pageSize,
                                            @RequestParam(required = false) String role,
                                            @RequestParam(required = false) Long classId,
                                            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(orgService.pageUsers(pageNo, pageSize, role, classId, keyword));
    }

    @PostMapping("/users")
    @RequireRole({Role.SYS_ADMIN})
    public ApiResponse<SysUser> createUser(@RequestBody CreateUserRequest req) {
        return ApiResponse.ok(orgService.createUser(req.getUser(), req.getPassword()));
    }

    @PutMapping("/users/{id}")
    @RequireRole({Role.SYS_ADMIN})
    public ApiResponse<SysUser> updateUser(@PathVariable Long id, @RequestBody SysUser input) {
        return ApiResponse.ok(orgService.updateUser(id, input));
    }

    @PostMapping("/users/{id}/reset-password")
    @RequireRole({Role.SYS_ADMIN})
    public ApiResponse<Void> resetPassword(@PathVariable Long id, @RequestBody ResetPasswordRequest req) {
        orgService.resetPassword(id, req.getPassword());
        return ApiResponse.ok();
    }

    @PostMapping("/users/{teacherId}/teaching")
    @RequireRole({Role.SYS_ADMIN})
    public ApiResponse<TeachingAssignment> assignTeaching(@PathVariable Long teacherId,
                                                          @RequestParam Long classId,
                                                          @RequestParam Long subjectId) {
        return ApiResponse.ok(orgService.assignTeaching(teacherId, classId, subjectId));
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/teaching-assignments/{id}")
    @RequireRole({Role.SYS_ADMIN})
    public ApiResponse<Void> removeTeaching(@PathVariable Long id) {
        orgService.removeTeaching(id);
        return ApiResponse.ok();
    }

    @GetMapping("/teaching-assignments")
    @RequireRole({Role.SYS_ADMIN, Role.ACADEMIC_ADMIN, Role.RESEARCH_LEADER, Role.TEACHER})
    public ApiResponse<List<TeachingAssignment>> teachingAssignments(
            @RequestParam(required = false) Long teacherId) {
        return ApiResponse.ok(orgService.teachingAssignments(teacherId));
    }

    /** FR-07-02 操作审计查询。 */
    @GetMapping("/audit-logs")
    @RequireRole({Role.SYS_ADMIN, Role.ACADEMIC_ADMIN})
    public ApiResponse<Page<AuditLog>> auditLogs(@RequestParam(defaultValue = "1") int pageNo,
                                                 @RequestParam(defaultValue = "20") int pageSize,
                                                 @RequestParam(required = false) String action,
                                                 @RequestParam(required = false) String result,
                                                 @RequestParam(required = false) Long actorId) {
        return ApiResponse.ok(orgService.pageAuditLogs(pageNo, pageSize, action, result, actorId));
    }
}
