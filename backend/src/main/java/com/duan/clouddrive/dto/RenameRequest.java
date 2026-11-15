package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RenameRequest {

    @NotBlank(message = "名称不能为空")
    @Size(max = 100, message = "名称不能超过 100 个字符")
    private String name;
}
