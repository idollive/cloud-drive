package com.duan.clouddrive.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** H2：批量移动请求。folderId=0 表示根目录。 */
@Data
@Schema(description = "批量移动文件请求")
public class BatchMoveRequest {

    @Schema(description = "文件 ID 列表，最多 200 个", example = "[1,2,3]")
    @NotEmpty(message = "请选择至少一个文件")
    @Size(max = 200, message = "一次最多操作 200 个文件")
    private List<Long> fileIds;

    @Schema(description = "目标文件夹 ID，0 表示根目录", example = "12")
    @NotNull(message = "目标文件夹不能为空")
    private Long folderId;
}