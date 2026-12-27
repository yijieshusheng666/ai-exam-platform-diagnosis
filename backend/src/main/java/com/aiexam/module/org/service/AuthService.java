package com.aiexam.module.org.service;

import com.aiexam.common.BizException;
import com.aiexam.common.enums.Role;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.PasswordHasher;
import com.aiexam.security.TokenService;
import com.aiexam.security.UserContext;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class AuthService {

    private final SysUserMapper sysUserMapper;
    private final TokenService tokenService;
    private final AuditService auditService;
    private final int maxFail;
    private final int lockMinutes;

    public AuthService(SysUserMapper sysUserMapper,
                       TokenService tokenService,
                       AuditService auditService,
                       @Value("${aiexam.security.login-max-fail:5}") int maxFail,
                       @Value("${aiexam.security.login-lock-minutes:30}") int lockMinutes) {
        this.sysUserMapper = sysUserMapper;
        this.tokenService = tokenService;
        this.auditService = auditService;
        this.maxFail = maxFail;
        this.lockMinutes = lockMinutes;
    }

    @Transactional(noRollbackFor = BizException.class)
    public Map<String, Object> login(String username, String password) {
        SysUser user = sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username).last("FOR UPDATE"));
        if (user == null) {
            throw BizException.unauthorized("用户名或密码错误");
        }
        if ("DISABLED".equals(user.getStatus())) {
            throw BizException.forbidden("账号已被停用");
        }
        // 登录失败五次锁定三十分钟
        if ("LOCKED".equals(user.getStatus()) && user.getLockUntil() == null) {
            throw BizException.forbidden("账号已锁定，请联系管理员");
        }
        if (user.getLockUntil() != null && user.getLockUntil().isAfter(LocalDateTime.now())) {
            throw BizException.forbidden("账号已锁定，请于 " + user.getLockUntil() + " 后再试");
        }

        if (!PasswordHasher.matches(password, user.getSalt(), user.getPasswordHash())) {
            int fail = ("LOCKED".equals(user.getStatus()) || user.getFailCount() == null ? 0 : user.getFailCount()) + 1;
            user.setStatus("ACTIVE");
            user.setLockUntil(null);
            user.setFailCount(fail);
            if (fail >= maxFail) {
                user.setLockUntil(LocalDateTime.now().plusMinutes(lockMinutes));
                user.setStatus("LOCKED");
            }
            sysUserMapper.updateById(user);
            auditService.recordFailed("AUTH_LOGIN", "USER", user.getId(),
                    Map.of("username", username, "failCount", fail));
            throw BizException.unauthorized(fail >= maxFail
                    ? "登录失败已达 " + maxFail + " 次，账号锁定 " + lockMinutes + " 分钟"
                    : "用户名或密码错误");
        }

        // 新登录挤占旧会话并记录
        if (user.getSessionToken() != null) {
            auditService.record("AUTH_SESSION_SUPERSEDED", "USER", user.getId(),
                    Map.of("reason", "新登录挤占旧会话"));
        }

        Role role = Role.of(user.getRole());
        TokenService.IssuedToken issued = tokenService.issue(
                user.getId(), user.getUsername(), user.getRealName(), role,
                user.getSchoolId(), user.getGradeId(), user.getClassId(), user.getSubjectId());

        user.setFailCount(0);
        user.setLockUntil(null);
        user.setStatus("ACTIVE");
        user.setSessionToken(issued.jti());
        user.setLastLoginAt(LocalDateTime.now());
        sysUserMapper.updateById(user);

        auditService.record("AUTH_LOGIN", "USER", user.getId(), Map.of("role", role.name()));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", issued.token());
        result.put("expiresAt", issued.expiresAt());
        result.put("user", profile(user));
        return result;
    }

    public Map<String, Object> currentProfile() {
        CurrentUser current = UserContext.require();
        SysUser user = sysUserMapper.selectById(current.getId());
        if (user == null) {
            throw BizException.unauthorized("账号不存在");
        }
        return profile(user);
    }

    @Transactional
    public void logout() {
        CurrentUser current = UserContext.require();
        sysUserMapper.update(null, new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, current.getId())
                .eq(SysUser::getSessionToken, current.getJti())
                .set(SysUser::getSessionToken, null));
        auditService.record("AUTH_LOGOUT", "USER", current.getId(), null);
    }

    private Map<String, Object> profile(SysUser user) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", user.getId());
        m.put("username", user.getUsername());
        m.put("realName", user.getRealName());
        m.put("role", user.getRole());
        m.put("roleLabel", Role.of(user.getRole()).getLabel());
        m.put("schoolId", user.getSchoolId());
        m.put("gradeId", user.getGradeId());
        m.put("classId", user.getClassId());
        m.put("subjectId", user.getSubjectId());
        m.put("noReviewPublish", Boolean.TRUE.equals(user.getNoReviewPublish()));
        return m;
    }
}
