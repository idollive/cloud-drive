package com.duan.clouddrive.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UploadCheckRequest {

    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名不能超过 255 个字符")
    private String name;

    @NotNull(message = "文件大小不能为空")
    @Min(value = 1, message = "文件大小必须大于 0")
    private Long size;

    @NotBlank(message = "文件哈希不能为空")
    @Pattern(regexp = "^[a-fA-F0-9]{64}$", message = "哈希需为 64 位十六进制字符串")
    private String sha256;

    private Long folderId = 0L;
}
