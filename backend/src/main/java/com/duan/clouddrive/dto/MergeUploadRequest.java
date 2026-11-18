package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
@Schema(description = "合并分片请求")
public class MergeUploadRequest {

    @Schema(description = "上传会话 ID")
    @NotBlank(message = "上传会话不能为空")
    private String uploadId;

    /** 覆盖上传目标文件 ID，为空表示新建文件 */
    @Schema(description = "覆盖上传目标文件 ID，省略表示新建文件", example = "12")
    private Long fileId;
}
