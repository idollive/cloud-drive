package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class MoveFolderRequest {

    /** 目标父文件夹 id，0 表示根目录 */
    @NotNull(message = "目标文件夹不能为空")
    private Long parentId;
}
