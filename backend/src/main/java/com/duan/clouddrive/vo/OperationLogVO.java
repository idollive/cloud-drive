package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.OperationLog;
import lombok.Data;

import java.time.LocalDateTime;

/** 管理端操作日志列表项。 */
@Data
public class OperationLogVO {

    private Long id;
    private Long userId;
    /** 操作人用户名（批量回填，匿名/已删除时为 null） */
    private String username;
    private String module;
    private String action;
    private String targetType;
    private Long targetId;
    private String detail;
    private String ip;
    private String userAgent;
    private LocalDateTime createTime;

    public static OperationLogVO from(OperationLog log, String username) {
        OperationLogVO vo = new OperationLogVO();
        vo.setId(log.getId());
        vo.setUserId(log.getUserId());
        vo.setUsername(username);
        vo.setModule(log.getModule());
        vo.setAction(log.getAction());
        vo.setTargetType(log.getTargetType());
        vo.setTargetId(log.getTargetId());
        vo.setDetail(log.getDetail());
        vo.setIp(log.getIp());
        vo.setUserAgent(log.getUserAgent());
        vo.setCreateTime(log.getCreateTime());
        return vo;
    }
}
