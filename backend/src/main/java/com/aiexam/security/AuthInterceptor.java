package com.aiexam.security;

import com.aiexam.common.BizException;
import com.aiexam.common.enums.Role;
import com.aiexam.module.org.entity.SysUser;
import com.aiexam.module.org.mapper.SysUserMapper;
import com.aiexam.module.org.service.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Arrays;
import java.util.Map;

/**
 * 鉴权拦截器。
 * - 校验令牌签名与有效期
 * - 限制同一账号多端登录：新登录挤占旧会话，旧令牌立即失效
 * - 按 {@link RequireRole} 校验功能权限
 * - 越权请求一律拒绝并记录审计日志
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final TokenService tokenService;
    private final SysUserMapper sysUserMapper;
    private final AuditService auditService;

    public AuthInterceptor(TokenService tokenService, SysUserMapper sysUserMapper,
                           AuditService auditService) {
        this.tokenService = tokenService;
        this.sysUserMapper = sysUserMapper;
        this.auditService = auditService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        try {
            return authenticate(request, handler);
        } catch (RuntimeException ex) {
            UserContext.clear();
            AuditService.RequestContextHolder.clear();
            throw ex;
        }
    }

    private boolean authenticate(HttpServletRequest request, Object handler) {
        AuditService.RequestContextHolder.setIp(clientIp(request));

        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }

        RequireRole requireRole = method.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = method.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole != null && requireRole.anonymous()) {
            return true;
        }

        CurrentUser user;
        try {
            user = tokenService.verify(extractToken(request));
        } catch (BizException e) {
            auditService.recordDenied("AUTH_TOKEN_INVALID", "HTTP",
                    request.getRequestURI(), Map.of("reason", e.getMessage()),
                    AuditService.RequestContextHolder.currentIp());
            throw e;
        }

        // 限制同一账号多端登录：仅最新签发的令牌有效
        SysUser db = sysUserMapper.selectById(user.getId());
        if (db == null || !"ACTIVE".equals(db.getStatus())) {
            throw BizException.unauthorized("账号不可用，请联系管理员");
        }
        if (db.getSessionToken() == null || !db.getSessionToken().equals(user.getJti())) {
            auditService.recordDenied("AUTH_SESSION_SUPERSEDED", "USER", user.getId(),
                    Map.of("reason", "账号已在其他设备登录"), clientIp(request));
            throw BizException.unauthorized("账号已在其他设备登录，当前会话已失效");
        }

        // 先写入上下文，使后续的拒绝审计能记录到操作人
        UserContext.set(user);

        if (requireRole != null && requireRole.value().length > 0) {
            boolean allowed = Arrays.asList(requireRole.value()).contains(user.getRole());
            if (!allowed) {
                auditService.recordDenied("PERMISSION_DENIED", "HTTP",
                        request.getRequestURI(),
                        Map.of("required", Arrays.toString(requireRole.value()),
                                "actual", user.getRole().name(),
                                "actor", user.getId()),
                        clientIp(request));
                throw BizException.forbidden("当前角色无权访问该功能");
            }
        }

        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        UserContext.clear();
        AuditService.RequestContextHolder.clear();
    }

    private String extractToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7).trim();
        }
        return null;
    }

    public static String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    /** 便捷方法：判断当前用户是否属于给定角色之一。 */
    public static boolean hasAnyRole(CurrentUser user, Role... roles) {
        return Arrays.asList(roles).contains(user.getRole());
    }
}
