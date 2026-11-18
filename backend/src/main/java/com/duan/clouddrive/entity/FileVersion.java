package com.duan.clouddrive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件历史版本（file_version）。
 */
@Data
@TableName("file_version")
public class FileVersion {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long fileId;
    private Integer versionNo;
    private String objectKey;
    private Long size;
    private String sha256;
    private String remark;
    private LocalDateTime createTime;
}