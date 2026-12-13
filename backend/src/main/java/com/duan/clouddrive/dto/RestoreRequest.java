package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

import java.util.List;

@Data
public class RestoreRequest {

    @NotEmpty(message = "请选择要恢复的条目")
    private List<Long> ids;

    @Pattern(regexp = "^(file|folder|share)$", message = "type 只能是 file、folder 或 share")
    private String type;
}
