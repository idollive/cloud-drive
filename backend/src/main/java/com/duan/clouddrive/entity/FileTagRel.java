package com.duan.clouddrive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件-标签关联（file_tag_rel）。
 */
@Data
@TableName("file_tag_rel")
public class FileTagRel {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long fileId;
    private Long tagId;
    private LocalDateTime createTime;
}