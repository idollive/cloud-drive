package com.duan.clouddrive.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UploadCheckVO {
    /** 是否命中秒传 */
    private boolean hit;
    private Long fileId;
    private String objectKey;
}
