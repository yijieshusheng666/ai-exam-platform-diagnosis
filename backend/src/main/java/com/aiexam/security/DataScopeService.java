package com.aiexam.security;

import com.aiexam.common.BizException;
import com.aiexam.module.org.entity.ClassInfo;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.entity.TeachingAssignment;
import com.aiexam.module.org.mapper.ClassInfoMapper;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.mapper.TeachingAssignmentMapper;
import com.aiexam.module.org.service.AuditService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 数据范围校验（表 2-2 角色权限矩阵）。
 * 数据范围分 本人 / 本班 / 本学科 / 全校 四级，
 * 在服务端依据令牌与资源归属双重校验，不信任前端传入的班级或学生标识。
 */
@Service
public class DataScopeService {

    private final SysUserMapper sysUserMapper;
    private final ClassInfoMapper classInfoMapper;
    private final TeachingAssignmentMapper teachingAssignmentMapper;
    private final AuditService auditService;

    public DataScopeService(SysUserMapper sysUserMapper,
                            ClassInfoMapper classInfoMapper,
                            TeachingAssignmentMapper teachingAssignmentMapper,
                            AuditService auditService) {
        this.sysUserMapper = sysUserMapper;
        this.classInfoMapper = classInfoMapper;
        this.teachingAssignmentMapper = teachingAssignmentMapper;
        this.auditService = auditService;
    }

    /** 当前用户可读的班级 id 集合。 */
    public Set<Long> readableClassIds(CurrentUser user) {
        return switch (user.getRole()) {
            case STUDENT -> user.getClassId() == null
                    ? Collections.emptySet() : Set.of(user.getClassId());
            case TEACHER -> {
                // 所授班级 + 担任班主任的班级
                Set<Long> ids = teachingAssignmentMapper.selectList(
                                new LambdaQueryWrapper<TeachingAssignment>()
                                        .eq(TeachingAssignment::getTeacherId, user.getId()))
                        .stream().map(TeachingAssignment::getClassId).collect(Collectors.toSet());
                ids.addAll(classInfoMapper.selectList(
                                new LambdaQueryWrapper<ClassInfo>()
                                        .eq(ClassInfo::getHeadTeacherId, user.getId()))
                        .stream().map(ClassInfo::getId).collect(Collectors.toSet()));
                yield ids;
            }
            // 教研组长跨班级查看本学科数据；教务与管理员为全校范围
            case RESEARCH_LEADER, ACADEMIC_ADMIN, SYS_ADMIN -> classInfoMapper.selectList(null).stream()
                    .map(ClassInfo::getId).collect(Collectors.toSet());
        };
    }

    /** 校验当前用户是否可读取指定班级的学情数据，越权时拒绝并记录审计日志。 */
    public void assertClassReadable(CurrentUser user, Long classId) {
        if (classId == null || !readableClassIds(user).contains(classId)) {
            auditService.recordDenied("DATA_SCOPE_CLASS", "CLASS", classId,
                    java.util.Map.of("actor", user.getId(), "role", user.getRole().name()),
                    AuditService.RequestContextHolder.currentIp());
            throw BizException.forbidden("无权访问该班级数据");
        }
    }

    /** 校验当前用户是否可读取指定学生的学情报告（本人 / 本班 / 本学科 / 全校）。 */
    public void assertStudentReadable(CurrentUser user, Long studentId) {
        if (Objects.equals(user.getId(), studentId)) {
            return;
        }
        if (user.isStudent()) {
            auditService.recordDenied("DATA_SCOPE_STUDENT", "USER", studentId,
                    java.util.Map.of("actor", user.getId()), AuditService.RequestContextHolder.currentIp());
            throw BizException.forbidden("学生只能查看本人数据");
        }
        SysUser student = sysUserMapper.selectById(studentId);
        if (student == null) {
            throw BizException.notFound("学生不存在");
        }
        assertClassReadable(user, student.getClassId());
    }

    /** 校验当前用户是否可读取指定作答会话（AC-14：学生 A 请求学生 B 的作答会话须拒绝）。 */
    public void assertSessionReadable(CurrentUser user, Long sessionStudentId, Long sessionId) {
        if (Objects.equals(user.getId(), sessionStudentId)) {
            return;
        }
        if (user.isStudent()) {
            auditService.recordDenied("DATA_SCOPE_SESSION", "SESSION", sessionId,
                    java.util.Map.of("actor", user.getId(), "owner", sessionStudentId),
                    AuditService.RequestContextHolder.currentIp());
            throw BizException.forbidden("无权访问他人作答会话");
        }
        SysUser student = sysUserMapper.selectById(sessionStudentId);
        if (student == null) {
            throw BizException.notFound("学生不存在");
        }
        assertClassReadable(user, student.getClassId());
    }

    /** 查询当前教师所授班级 id 列表（用于列表过滤）。 */
    public List<Long> teachingClassIdList(CurrentUser user) {
        return List.copyOf(readableClassIds(user));
    }
}
