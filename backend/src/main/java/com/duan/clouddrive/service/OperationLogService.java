package com.duan.clouddrive.service;

import com.duan.clouddrive.entity.OperationLog;
import com.duan.clouddrive.mapper.OperationLogMapper;
import com.duan.clouddrive.util.RequestUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 操作日志记录，失败不影响主流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final OperationLogMapper operationLogMapper;

    public void record(Long userId, String module, String action, String targetType, Long targetId, String detail) {
        try {
            OperationLog logEntity = new OperationLog();
            logEntity.setUserId(userId);
            logEntity.setModule(module);
            logEntity.setAction(action);
            logEntity.setTargetType(targetType);
            logEntity.setTargetId(targetId);
            logEntity.setDetail(detail);
            logEntity.setIp(RequestUtils.currentClientIp());
            logEntity.setUserAgent(RequestUtils.currentUserAgent());
            logEntity.setCreateTime(LocalDateTime.now());
            operationLogMapper.insert(logEntity);
        } catch (Exception e) {
            log.warn("操作日志写入失败: {}", e.getMessage());
        }
    }
}
