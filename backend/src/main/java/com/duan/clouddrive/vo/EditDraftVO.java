package com.duan.clouddrive.vo;

import lombok.Data;

/** 编辑草稿（服务端 Redis 暂存，供断线/刷新恢复）。 */
@Data
public class EditDraftVO {
    private Long userId;
    private Integer baseVersion;
    private String content;
    private String savedAt;
}
