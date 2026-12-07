package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 在线创建文本文件请求（md/txt/csv）：内容直接写入并生成初始版本。 */
@Data
public class CreateFileRequest {

    @NotBlank(message = "文件名不能为空")
    @Size(max = 100, message = "文件名不能超过 100 个字符")
    private String name;

    /** 目标目录 id；为空表示根目录。 */
    private Long folderId;

    /** 文件内容（UTF-8 文本）；为空按空文件处理。 */
    @Size(max = 1000000, message = "内容不能超过 100 万字符")
    private String content;
}
