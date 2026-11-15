package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UploadStatusVO {
    private String uploadId;
    /** 0 上传中 1 完成 2 过期 */
    private int status;
    private int totalChunks;
    private List<Integer> uploadedChunks;
    private LocalDateTime expireTime;
}
