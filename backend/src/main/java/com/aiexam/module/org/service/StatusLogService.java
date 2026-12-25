package com.aiexam.module.org.service;

import com.aiexam.module.org.entity.StatusLog;
import com.aiexam.module.org.mapper.StatusLogMapper;
import com.aiexam.security.CurrentUser;
import com.aiexam.security.UserContext;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/** 状态跃迁记录服务。 */
@Service
public class StatusLogService {

    private final StatusLogMapper statusLogMapper;

    public StatusLogService(StatusLogMapper statusLogMapper) {
        this.statusLogMapper = statusLogMapper;
    }

    public void log(String entityType, Long entityId, String fromStatus, String toStatus, String remark) {
        CurrentUser user = UserContext.get();
        StatusLog log = new StatusLog();
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setFromStatus(fromStatus);
        log.setToStatus(toStatus);
        log.setOperatorId(user == null ? null : user.getId());
        log.setRemark(remark);
        log.setCreatedAt(LocalDateTime.now());
        statusLogMapper.insert(log);
    }

    public List<StatusLog> history(String entityType, Long entityId) {
        return statusLogMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StatusLog>()
                        .eq(StatusLog::getEntityType, entityType)
                        .eq(StatusLog::getEntityId, entityId)
                        .orderByAsc(StatusLog::getCreatedAt, StatusLog::getId));
    }
}
