package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 公开分享校验提取码请求。
 */
@Data
@Schema(description = "公开分享校验提取码请求")
public class VerifyExtractCodeRequest {

    /** 提取码（无提取码的分享可省略） */
    @Schema(description = "提取码（无提取码的分享可省略）", example = "2468")
    private String extractCode;
}
