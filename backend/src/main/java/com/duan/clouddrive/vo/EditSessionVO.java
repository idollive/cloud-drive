package com.duan.clouddrive.vo;

import lombok.Data;

/** 打开编辑会话返回：锁令牌、基准版本与可恢复草稿。 */
@Data
public class EditSessionVO {
    private Long fileId;
    private String name;
    private String lockToken;
    private Integer baseVersion;
    private EditDraftVO draft;
}
