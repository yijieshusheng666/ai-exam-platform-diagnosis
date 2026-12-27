package com.aiexam.module.org.service;

import com.aiexam.common.BizException;
import com.aiexam.common.enums.Role;
import com.aiexam.module.org.entity.AuditLog;
import com.aiexam.module.org.entity.ClassInfo;
import com.aiexam.module.org.entity.Grade;
import com.aiexam.module.org.entity.School;
import com.aiexam.module.org.entity.Subject;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.entity.TeachingAssignment;
import com.aiexam.module.org.mapper.AuditLogMapper;
import com.aiexam.module.org.mapper.ClassInfoMapper;
import com.aiexam.module.org.mapper.GradeMapper;
import com.aiexam.module.org.mapper.SchoolMapper;
import com.aiexam.module.org.mapper.SubjectMapper;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.mapper.TeachingAssignmentMapper;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.DataScopeService;
import com.aiexam.security.PasswordHasher;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 组织与账号服务（FR-07-01）与操作审计查询（FR-07-02）。
 * 权限依据表 2-2「账号与组织」行：仅系统管理员写。
 */
@Service
public class OrgService {

    private final DataScopeService scope;
    private final SchoolMapper schoolMapper;
    private final GradeMapper gradeMapper;
    private final ClassInfoMapper classInfoMapper;
    private final SubjectMapper subjectMapper;
    private final SysUserMapper sysUserMapper;
    private final TeachingAssignmentMapper teachingAssignmentMapper;
    private final AuditLogMapper auditLogMapper;
    private final AuditService auditService;

    public OrgService(DataScopeService scope, SchoolMapper schoolMapper,
                      GradeMapper gradeMapper,
                      ClassInfoMapper classInfoMapper,
                      SubjectMapper subjectMapper,
                      SysUserMapper sysUserMapper,
                      TeachingAssignmentMapper teachingAssignmentMapper,
                      AuditLogMapper auditLogMapper,
                      AuditService auditService) {
        this.scope = scope;
        this.schoolMapper = schoolMapper;
        this.gradeMapper = gradeMapper;
        this.classInfoMapper = classInfoMapper;
        this.subjectMapper = subjectMapper;
        this.sysUserMapper = sysUserMapper;
        this.teachingAssignmentMapper = teachingAssignmentMapper;
        this.auditLogMapper = auditLogMapper;
        this.auditService = auditService;
    }

    // ------------------------------------------------------------------
    // 组织结构
    // ------------------------------------------------------------------

    public Map<String, Object> organizationTree() {
        List<School> schools = schoolMapper.selectList(null);
        List<Grade> grades = gradeMapper.selectList(null);
        List<ClassInfo> classes = classes(null);

        List<Map<String, Object>> result = new java.util.ArrayList<>();
        for (School s : schools) {
            Map<String, Object> schoolNode = new LinkedHashMap<>();
            schoolNode.put("id", s.getId());
            schoolNode.put("name", s.getName());
            List<Map<String, Object>> gradeNodes = new java.util.ArrayList<>();
            for (Grade g : grades) {
                if (!g.getSchoolId().equals(s.getId())) {
                    continue;
                }
                Map<String, Object> gradeNode = new LinkedHashMap<>();
                gradeNode.put("id", g.getId());
                gradeNode.put("name", g.getName());
                List<Map<String, Object>> classNodes = new java.util.ArrayList<>();
                for (ClassInfo c : classes) {
                    if (!c.getGradeId().equals(g.getId())) {
                        continue;
                    }
                    Map<String, Object> classNode = new LinkedHashMap<>();
                    classNode.put("id", c.getId());
                    classNode.put("name", c.getName());
                    classNode.put("headTeacherId", c.getHeadTeacherId());
                    classNodes.add(classNode);
                }
                gradeNode.put("classes", classNodes);
                gradeNodes.add(gradeNode);
            }
            schoolNode.put("grades", gradeNodes);
            result.add(schoolNode);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("schools", result);
        out.put("subjects", subjectMapper.selectList(null));
        return out;
    }

    public List<Subject> subjects() {
        return subjectMapper.selectList(null);
    }

    public List<ClassInfo> classes(Long gradeId) {
        LambdaQueryWrapper<ClassInfo> qw = new LambdaQueryWrapper<>();
        if (gradeId != null) {
            qw.eq(ClassInfo::getGradeId, gradeId);
        }
        if (UserContext.require().isTeacher()) {
            var ids = scope.readableClassIds(UserContext.require());
            if (ids.isEmpty()) return List.of();
            qw.in(ClassInfo::getId, ids);
        }
        return classInfoMapper.selectList(qw);
    }

    @Transactional
    public ClassInfo createClass(ClassInfo input) {
        requireSysAdmin();
        if (input.getName() == null || input.getName().isBlank()) {
            throw new BizException("班级名称不能为空");
        }
        if (input.getGradeId() == null || gradeMapper.selectById(input.getGradeId()) == null) {
            throw new BizException("年级不存在");
        }
        input.setId(null);
        if (input.getSchoolId() == null) {
            input.setSchoolId(gradeMapper.selectById(input.getGradeId()).getSchoolId());
        }
        classInfoMapper.insert(input);
        auditService.record("CLASS_CREATE", "CLASS", input.getId(), Map.of("name", input.getName()));
        return input;
    }

    // ------------------------------------------------------------------
    // 账号
    // ------------------------------------------------------------------

    public Page<SysUser> pageUsers(int pageNo, int pageSize, String role, Long classId, String keyword) {
        LambdaQueryWrapper<SysUser> qw = new LambdaQueryWrapper<>();
        if (UserContext.require().isTeacher()) {
            var ids = scope.readableClassIds(UserContext.require());
            if (ids.isEmpty()) return new Page<>(pageNo, pageSize);
            qw.eq(SysUser::getRole, "STUDENT").in(SysUser::getClassId, ids);
        }
        if (role != null && !role.isBlank()) {
            qw.eq(SysUser::getRole, role);
        }
        if (classId != null) {
            qw.eq(SysUser::getClassId, classId);
        }
        if (keyword != null && !keyword.isBlank()) {
            qw.and(w -> w.like(SysUser::getUsername, keyword).or().like(SysUser::getRealName, keyword));
        }
        qw.orderByAsc(SysUser::getId);
        Page<SysUser> page = sysUserMapper.selectPage(new Page<>(pageNo, pageSize), qw);
        // 不回传密码哈希与盐
        for (SysUser u : page.getRecords()) {
            u.setPasswordHash(null);
            u.setSalt(null);
        }
        return page;
    }

    /** 创建账号。密码加盐哈希存储。 */
    @Transactional
    public SysUser createUser(SysUser input, String rawPassword) {
        requireSysAdmin();
        if (input == null || input.getUsername() == null || input.getUsername().isBlank()) {
            throw new BizException("用户名不能为空");
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new BizException("密码长度至少 6 位");
        }
        if (sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, input.getUsername())) > 0) {
            throw new BizException("用户名已存在");
        }
        Role.of(input.getRole());
        validateProfile(input);

        input.setId(null);
        input.setSalt(PasswordHasher.newSalt());
        input.setPasswordHash(PasswordHasher.hash(rawPassword, input.getSalt()));
        input.setStatus("ACTIVE");
        input.setFailCount(0);
        input.setLockUntil(null);
        input.setSessionToken(null);
        input.setCreatedAt(LocalDateTime.now());
        if (input.getNoReviewPublish() == null) {
            input.setNoReviewPublish(false);
        }
        sysUserMapper.insert(input);
        auditService.record("USER_CREATE", "USER", input.getId(),
                Map.of("username", input.getUsername(), "role", input.getRole()));
        input.setPasswordHash(null);
        input.setSalt(null);
        return input;
    }

    /** 修改账号（含角色、班级、免审直接发布权限）。 */
    @Transactional
    public SysUser updateUser(Long id, SysUser input) {
        requireSysAdmin();
        SysUser existing = sysUserMapper.selectById(id);
        if (existing == null) {
            throw BizException.notFound("账号不存在");
        }
        if (input.getRole() != null) {
            Role.of(input.getRole());
            existing.setRole(input.getRole());
        }
        if (input.getRealName() != null) {
            existing.setRealName(input.getRealName());
        }
        if (input.getClassId() != null) {
            existing.setClassId(input.getClassId());
        }
        if (input.getSubjectId() != null) {
            existing.setSubjectId(input.getSubjectId());
        }
        if (input.getNoReviewPublish() != null) {
            existing.setNoReviewPublish(input.getNoReviewPublish());
        }
        if (input.getStatus() != null) {
            if (!List.of("ACTIVE", "DISABLED", "LOCKED").contains(input.getStatus())) {
                throw new BizException("账号状态无效");
            }
            if ("ACTIVE".equals(input.getStatus())) {
                existing.setLockUntil(null);
                existing.setFailCount(0);
            }
            existing.setStatus(input.getStatus());
        }
        validateProfile(existing);
        if (id.equals(UserContext.require().getId()) && (!"SYS_ADMIN".equals(existing.getRole())
                || !"ACTIVE".equals(existing.getStatus()))) {
            throw new BizException("不能停用当前账号或取消自己的管理员角色");
        }
        existing.setSessionToken(null);
        sysUserMapper.updateById(existing);
        auditService.record("USER_UPDATE", "USER", id,
                Map.of("role", existing.getRole(), "status", existing.getStatus()));
        existing.setPasswordHash(null);
        existing.setSalt(null);
        return existing;
    }

    private void validateProfile(SysUser user) {
        if (user.getRealName() == null || user.getRealName().isBlank()) throw new BizException("姓名不能为空");
        if ("STUDENT".equals(user.getRole())) {
            ClassInfo clazz = user.getClassId() == null ? null : classInfoMapper.selectById(user.getClassId());
            if (clazz == null) throw new BizException("请为学生选择有效班级");
            user.setSchoolId(clazz.getSchoolId());
            user.setGradeId(clazz.getGradeId());
        } else {
            user.setClassId(null);
        }
        if (!"TEACHER".equals(user.getRole()) && !"RESEARCH_LEADER".equals(user.getRole())) {
            user.setSubjectId(null);
            user.setNoReviewPublish(false);
        }
    }

    /** 重置密码。 */
    @Transactional
    public void resetPassword(Long id, String rawPassword) {
        requireSysAdmin();
        SysUser existing = sysUserMapper.selectById(id);
        if (existing == null) {
            throw BizException.notFound("账号不存在");
        }
        if (rawPassword == null || rawPassword.length() < 6) {
            throw new BizException("密码长度至少 6 位");
        }
        existing.setSalt(PasswordHasher.newSalt());
        existing.setPasswordHash(PasswordHasher.hash(rawPassword, existing.getSalt()));
        existing.setFailCount(0);
        existing.setLockUntil(null);
        if (!"DISABLED".equals(existing.getStatus())) existing.setStatus("ACTIVE");
        existing.setSessionToken(null);
        sysUserMapper.updateById(existing);
        auditService.record("USER_RESET_PASSWORD", "USER", id, null);
    }

    /** 教师任课关系：教师只能访问所授班级数据。 */
    @Transactional
    public TeachingAssignment assignTeaching(Long teacherId, Long classId, Long subjectId) {
        requireSysAdmin();
        SysUser teacher = sysUserMapper.selectById(teacherId);
        if (teacher == null || !"TEACHER".equals(teacher.getRole())
                || classInfoMapper.selectById(classId) == null || subjectMapper.selectById(subjectId) == null) {
            throw new BizException("请检查教师、班级和学科");
        }
        long exists = teachingAssignmentMapper.selectCount(new LambdaQueryWrapper<TeachingAssignment>()
                .eq(TeachingAssignment::getTeacherId, teacherId)
                .eq(TeachingAssignment::getClassId, classId)
                .eq(TeachingAssignment::getSubjectId, subjectId));
        if (exists > 0) {
            throw BizException.conflict("该任课关系已存在");
        }
        TeachingAssignment ta = new TeachingAssignment();
        ta.setTeacherId(teacherId);
        ta.setClassId(classId);
        ta.setSubjectId(subjectId);
        teachingAssignmentMapper.insert(ta);
        auditService.record("TEACHING_ASSIGN", "USER", teacherId,
                Map.of("classId", classId, "subjectId", subjectId));
        return ta;
    }

    @Transactional
    public void removeTeaching(Long id) {
        requireSysAdmin();
        TeachingAssignment assignment = teachingAssignmentMapper.selectById(id);
        if (assignment == null) throw BizException.notFound("任课关系不存在");
        teachingAssignmentMapper.deleteById(id);
        auditService.record("TEACHING_REMOVE", "USER", assignment.getTeacherId(),
                Map.of("classId", assignment.getClassId(), "subjectId", assignment.getSubjectId()));
    }

    public List<TeachingAssignment> teachingAssignments(Long teacherId) {
        LambdaQueryWrapper<TeachingAssignment> qw = new LambdaQueryWrapper<>();
        if (UserContext.require().isTeacher()) teacherId = UserContext.require().getId();
        if (teacherId != null) {
            qw.eq(TeachingAssignment::getTeacherId, teacherId);
        }
        return teachingAssignmentMapper.selectList(qw);
    }

    // ------------------------------------------------------------------
    // 审计日志
    // ------------------------------------------------------------------

    public Page<AuditLog> pageAuditLogs(int pageNo, int pageSize, String action,
                                        String result, Long actorId) {
        LambdaQueryWrapper<AuditLog> qw = new LambdaQueryWrapper<>();
        if (action != null && !action.isBlank()) {
            qw.like(AuditLog::getAction, action);
        }
        if (result != null && !result.isBlank()) {
            qw.eq(AuditLog::getResult, result);
        }
        if (actorId != null) {
            qw.eq(AuditLog::getActorId, actorId);
        }
        qw.orderByDesc(AuditLog::getId);
        return auditLogMapper.selectPage(new Page<>(pageNo, pageSize), qw);
    }

    private void requireSysAdmin() {
        CurrentUser user = UserContext.require();
        if (!user.isSysAdmin()) {
            auditService.recordDenied("ORG_WRITE_DENIED", "ORG", null,
                    Map.of("actor", user.getId(), "role", user.getRole().name()), null);
            throw BizException.forbidden("仅系统管理员可维护账号与组织");
        }
    }
}
