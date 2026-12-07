package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.FileInfo;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class FileVO {

    private Long id;
    private Long folderId;
    private String name;
    private String ext;
    private Long size;
    private String sha256;
    private String mimeType;
    private Integer currentVersion;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    /** 历史版本条数（C4，仅详情返回） */
    private Integer versionCount;
    /** 标签列表（C5，仅详情返回） */
    private List<TagVO> tags;

    public static FileVO from(FileInfo file) {
        FileVO vo = new FileVO();
        vo.setId(file.getId());
        vo.setFolderId(file.getFolderId());
        vo.setName(file.getName());
        vo.setExt(file.getExt());
        vo.setSize(file.getSize());
        vo.setSha256(file.getSha256());
        vo.setMimeType(file.getMimeType());
        vo.setCurrentVersion(file.getCurrentVersion());
        vo.setCreateTime(file.getCreateTime());
        vo.setUpdateTime(file.getUpdateTime());
        return vo;
    }
}
