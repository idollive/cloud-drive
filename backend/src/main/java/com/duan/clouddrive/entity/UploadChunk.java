package com.duan.clouddrive.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 上传分片（upload_chunk）。 */
@Data
@TableName("upload_chunk")
public class UploadChunk {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String uploadId;
    private Integer chunkIndex;
    private Integer chunkSize;
    private String chunkSha256;
    private String tempObjectKey;
    private Integer status;
    private LocalDateTime createTime;
}
