package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分享目录条目（文件夹分享的下一层，或游客上传后的文件）。
 */
@Data
public class ShareItemVO {

    private Long fileId;
    private Long folderId;
    private String name;
    private Long size;
    /** 是否为文件夹 */
    private Boolean isFolder;
    private LocalDateTime createTime;

    public static ShareItemVO ofFile(FileInfo file) {
        ShareItemVO vo = new ShareItemVO();
        vo.setFileId(file.getId());
        vo.setFolderId(file.getFolderId());
        vo.setName(file.getName());
        vo.setSize(file.getSize());
        vo.setIsFolder(false);
        vo.setCreateTime(file.getCreateTime());
        return vo;
    }

    public static ShareItemVO ofFolder(Folder folder) {
        ShareItemVO vo = new ShareItemVO();
        vo.setFolderId(folder.getId());
        vo.setName(folder.getName());
        vo.setIsFolder(true);
        vo.setCreateTime(folder.getCreateTime());
        return vo;
    }
}
