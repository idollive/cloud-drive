package com.duan.clouddrive.dto;

import lombok.Data;

/**
 * 文件移动/复制的目标目录请求。
 * 文档约定字段为 folderId，为兼容既有客户端同时接受 parentId，二者至少提供一个。
 */
@Data
public class FileMoveRequest {

    /** 目标文件夹 id，0 表示根目录（文档字段） */
    private Long folderId;

    /** 目标文件夹 id（旧字段，兼容保留） */
    private Long parentId;

    /** 返回最终目标目录；两者都为空时返回 null，由调用方报参数错误。 */
    public Long resolveTarget() {
        if (folderId != null) {
            return folderId;
        }
        return parentId;
    }
}
