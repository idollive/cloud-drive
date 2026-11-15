package com.duan.clouddrive.vo;

import com.duan.clouddrive.entity.Folder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class FolderVO {

    private Long id;
    private Long parentId;
    private String name;
    private Integer depth;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private List<FolderVO> children = new ArrayList<>();

    public static FolderVO from(Folder folder) {
        FolderVO vo = new FolderVO();
        vo.setId(folder.getId());
        vo.setParentId(folder.getParentId());
        vo.setName(folder.getName());
        vo.setDepth(folder.getDepth());
        vo.setCreateTime(folder.getCreateTime());
        vo.setUpdateTime(folder.getUpdateTime());
        return vo;
    }
}
