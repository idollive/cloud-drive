package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.FileTag;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 标签视图。 */
@Data
@Schema(description = "标签信息")
public class TagVO {

    @Schema(description = "标签 id")
    private Long id;

    @Schema(description = "标签名称")
    private String name;

    @Schema(description = "颜色")
    private String color;

    /** 关联文件数（C5：标签列表返回，只统计未删除文件） */
    @Schema(description = "关联文件数")
    private Integer fileCount;

    public static TagVO from(FileTag tag) {
        TagVO vo = new TagVO();
        vo.setId(tag.getId());
        vo.setName(tag.getName());
        vo.setColor(tag.getColor());
        return vo;
    }
}
