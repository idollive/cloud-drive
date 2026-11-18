package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/** 设置文件标签请求（C5）：覆盖式，传空数组表示清空。 */
@Data
@Schema(description = "设置文件标签请求")
public class SetFileTagsRequest {

    @NotNull(message = "标签列表不能为空")
    @Schema(description = "标签 id 列表（去重后最多 10 个，空数组表示清空）", example = "[1,2]")
    private List<Long> tagIds;
}
