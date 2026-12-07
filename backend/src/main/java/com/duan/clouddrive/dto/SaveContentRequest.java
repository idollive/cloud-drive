package com.duan.clouddrive.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 在线编辑保存请求（Markdown 文本内容）。 */
@Data
public class SaveContentRequest {

    @NotNull(message = "内容不能为空")
    private String content;

    /** 编辑开始时读取的版本号，用于乐观并发校验；为空表示不校验。 */
    private Integer baseVersion;

    /** 版本备注，默认“在线编辑保存”。 */
    private String remark;
}
