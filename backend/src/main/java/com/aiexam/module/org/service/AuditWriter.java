package com.aiexam.module.org.service;

import com.aiexam.common.JsonUtils;
import com.aiexam.module.org.entity.AuditLog;
import com.aiexam.module.org.mapper.AuditLogMapper;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 审计日志写入器。
 *
 * 使用 REQUIRES_NEW 独立事务：越权拒绝、校验失败等场景发生在会回滚的业务事务中，
 * 审计记录必须独立提交，否则会随业务事务一起回滚而丢失。
 */
@Component
public class AuditWriter {

    private static final Logger log = LoggerFactory.getLogger(AuditWriter.class);

    private final AuditLogMapper auditLogMapper;

    public AuditWriter(AuditLogMapper auditLogMapper) {
        this.auditLogMapper = auditLogMapper;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void write(String action, String targetType, Object targetId, Object detail,
                      String result, String ip) {
        try {
            AuditLog entity = new AuditLog();
            CurrentUser user = UserContext.get();
            if (user != null) {
                entity.setActorId(user.getId());
                entity.setActorRole(user.getRole().name());
            }
            entity.setAction(action);
            entity.setTargetType(targetType);
            entity.setTargetId(targetId == null ? null : String.valueOf(targetId));
            entity.setDetail(detail == null ? null
                    : (detail instanceof String ? (String) detail : JsonUtils.toJson(detail)));
            entity.setResult(result);
            entity.setIp(ip);
            entity.setCreatedAt(LocalDateTime.now());
            auditLogMapper.insert(entity);
        } catch (Exception e) {
            // 审计写入失败不得阻断主流程
            log.error("审计日志写入失败 action={}", action, e);
        }
    }
}
