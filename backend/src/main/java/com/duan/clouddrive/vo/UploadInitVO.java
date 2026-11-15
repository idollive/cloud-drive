package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UploadInitVO {
    private String uploadId;
    private int chunkSize;
    private int totalChunks;
    private List<Integer> uploadedChunks;
    private LocalDateTime expireTime;
}
