package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.SysConfig;
import lombok.Data;

import java.time.LocalDateTime;

/** 管理端系统配置项。 */
@Data
public class AdminConfigVO {

    private Long id;
    private String configKey;
    private String configValue;
    private String remark;
    private LocalDateTime updateTime;

    public static AdminConfigVO from(SysConfig config) {
        AdminConfigVO vo = new AdminConfigVO();
        vo.setId(config.getId());
        vo.setConfigKey(config.getConfigKey());
        vo.setConfigValue(config.getConfigValue());
        vo.setRemark(config.getRemark());
        vo.setUpdateTime(config.getUpdateTime());
        return vo;
    }
}
