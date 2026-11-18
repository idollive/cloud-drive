package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UploadInitRequest {

    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名不能超过 255 个字符")
    private String fileName;

    @NotNull(message = "文件大小不能为空")
    @Min(value = 1, message = "文件大小必须大于 0")
    private Long fileSize;

    @NotBlank(message = "文件哈希不能为空")
    @Pattern(regexp = "^[a-fA-F0-9]{64}$", message = "哈希需为 64 位十六进制字符串")
    private String sha256;

    /** 目标目录，默认根目录 0 */
    private Long folderId = 0L;

    /** 分片大小（字节），省略使用服务端默认值 */
    private Integer chunkSize;

    /** 覆盖上传目标文件 ID，为空表示新建文件（C4） */
    @Schema(description = "覆盖上传目标文件 ID，省略表示新建文件", example = "12")
    private Long fileId;
}
