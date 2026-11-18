package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.ShareAccessLog;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.beans.BeanUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 分享详情：分享信息 + 最近访问日志（最近 20 条）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ShareDetailVO extends ShareVO {

    private List<AccessLogItem> recentLogs = new ArrayList<>();

    public static ShareDetailVO from(ShareVO base, List<AccessLogItem> recentLogs) {
        ShareDetailVO vo = new ShareDetailVO();
        BeanUtils.copyProperties(base, vo);
        vo.setRecentLogs(recentLogs == null ? new ArrayList<>() : recentLogs);
        return vo;
    }

    /**
     * 访问日志条目。
     */
    @Data
    public static class AccessLogItem {

        private String visitorIp;
        private String userAgent;
        /** 行为：VIEW 访问 / DOWNLOAD 下载 / UPLOAD 上传 */
        private String action;
        private Integer success;
        private LocalDateTime createTime;

        public static AccessLogItem from(ShareAccessLog logEntity) {
            AccessLogItem item = new AccessLogItem();
            item.setVisitorIp(logEntity.getVisitorIp());
            item.setUserAgent(logEntity.getUserAgent());
            item.setAction(logEntity.getAction());
            item.setSuccess(logEntity.getSuccess());
            item.setCreateTime(logEntity.getCreateTime());
            return item;
        }
    }
}
