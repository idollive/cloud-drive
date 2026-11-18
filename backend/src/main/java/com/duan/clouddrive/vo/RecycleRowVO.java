package com.duan.clouddrive.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 回收站分页 SQL 的扁平投影行（TD4）：UNION ALL 合并 file_info 与 folder 后统一列。
 * 仅供 mapper 分页查询使用，Service 再映射为 {@link RecycleItemVO} 保持前端兼容。
 */
@Data
public class RecycleRowVO {

    /** file / folder */
    private String type;
    /** 条目 ID（文件或文件夹主键） */
    private Long fileId;
    /** 所属父 ID（文件的 folder_id / 文件夹的 parent_id） */
    private Long folderId;
    private String name;
    private Long size;
    private LocalDateTime deletedTime;
}
