package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.FileInfo;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class FileVO {

    private Long id;
    private Long folderId;
    private String name;
    private String ext;
    private Long size;
    private String sha256;
    private String mimeType;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static FileVO from(FileInfo file) {
        FileVO vo = new FileVO();
        vo.setId(file.getId());
        vo.setFolderId(file.getFolderId());
        vo.setName(file.getName());
        vo.setExt(file.getExt());
        vo.setSize(file.getSize());
        vo.setSha256(file.getSha256());
        vo.setMimeType(file.getMimeType());
        vo.setCreateTime(file.getCreateTime());
        vo.setUpdateTime(file.getUpdateTime());
        return vo;
    }
}
