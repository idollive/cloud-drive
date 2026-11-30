package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** H2：批量操作的文件 ID 列表（最多 200 个）。 */
@Data
@Schema(description = "批量文件 ID 列表")
public class BatchIdsRequest {

    @Schema(description = "文件 ID 列表，最多 200 个", example = "[1,2,3]")
    @NotEmpty(message = "请选择至少一个文件")
    @Size(max = 200, message = "一次最多操作 200 个文件")
    private List<Long> fileIds;
}