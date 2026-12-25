package com.aiexam.module.org.service;

import com.aiexam.security.CurrentUser;
import com.aiexam.security.UserContext;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 操作审计（FR-07-02）：记录题目修改、成绩调整、导出等敏感操作，
 * 以及越权请求被拒绝的事件（AC-14）。
 *
 * 实际写入委托给 {@link AuditWriter}，以独立事务提交，
 * 避免越权拒绝等场景下审计记录随业务事务回滚而丢失。
 */
@Service
public class AuditService {

    private final AuditWriter auditWriter;

    public AuditService(AuditWriter auditWriter) {
        this.auditWriter = auditWriter;
    }

    public void record(String action, String targetType, Object targetId, Object detail) {
        auditWriter.write(action, targetType, targetId, detail, "SUCCESS", currentIp());
    }

    /** 越权或校验失败：拒绝访问并记录审计日志。 */
    public void recordDenied(String action, String targetType, Object targetId, Object detail, String ip) {
        auditWriter.write(action, targetType, targetId, detail, "DENIED",
                ip == null ? currentIp() : ip);
    }

    public void recordFailed(String action, String targetType, Object targetId, Object detail) {
        auditWriter.write(action, targetType, targetId, detail, "FAILED", currentIp());
    }

    private String currentIp() {
        return RequestContextHolder.currentIp();
    }

    /** 供审计模块与拦截器共享的请求 IP 上下文。 */
    public static final class RequestContextHolder {
        private static final ThreadLocal<String> IP = new ThreadLocal<>();

        private RequestContextHolder() {
        }

        public static void setIp(String ip) {
            IP.set(ip);
        }

        public static String currentIp() {
            String v = IP.get();
            return v == null ? "unknown" : v;
        }

        public static void clear() {
            IP.remove();
        }
    }

    public static Map<String, Object> detail(String key, Object value) {
        return Map.of(key, value);
    }
}
