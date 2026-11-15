package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class MergeUploadRequest {

    @NotBlank(message = "上传会话不能为空")
    private String uploadId;
}
