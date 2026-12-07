package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 自动保存草稿请求。 */
@Data
public class SaveDraftRequest {
    private String lockToken;
    private Integer baseVersion;
    @NotNull(message = "内容不能为空")
    private String content;
}
