package com.duan.clouddrive.vo;

import lombok.Data;

import java.time.LocalDateTime;

/** 管理端全站文件下钻行（只读，按大小降序）。 */
@Data
public class AdminFileVO {

    private Long id;
    private String name;
    private Long size;
    private Long folderId;
    private String ext;
    private String username;
    private LocalDateTime createTime;
}