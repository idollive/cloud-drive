package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.FileVersion;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件历史版本（C4）。
 */
@Data
public class FileVersionVO {

    private Long id;
    private Integer versionNo;
    private Long size;
    private String sha256;
    private String remark;
    private LocalDateTime createTime;
    /** 是否为当前版本 */
    private Boolean isCurrent;

    public static FileVersionVO from(FileVersion version, boolean current) {
        FileVersionVO vo = new FileVersionVO();
        vo.setId(version.getId());
        vo.setVersionNo(version.getVersionNo());
        vo.setSize(version.getSize());
        vo.setSha256(version.getSha256());
        vo.setRemark(version.getRemark());
        vo.setCreateTime(version.getCreateTime());
        vo.setIsCurrent(current);
        return vo;
    }
}
