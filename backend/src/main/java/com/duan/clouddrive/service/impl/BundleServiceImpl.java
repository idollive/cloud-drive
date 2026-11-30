package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.BundleService;
import com.duan.clouddrive.service.ZipItem;
import com.duan.clouddrive.service.ZipService;
import com.duan.clouddrive.service.ZipSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BundleServiceImpl implements BundleService {

    private final FolderMapper folderMapper;
    private final FileInfoMapper fileInfoMapper;
    private final ZipService zipService;

    @Override
    public String folderZipName(Long folderId) {
        Long userId = SecurityUtils.currentUserId();
        return requireFolder(userId, folderId).getName() + ".zip";
    }

    @Override
    public void writeFolderZip(Long folderId, OutputStream outputStream) {
        Long userId = SecurityUtils.currentUserId();
        Folder root = requireFolder(userId, folderId);
        zipService.writeZip(collectFolderItems(userId, root), outputStream);
    }

    @Override
    public void writeFilesZip(List<Long> fileIds, OutputStream outputStream) {
        Long userId = SecurityUtils.currentUserId();
        List<FileInfo> files = fileInfoMapper.selectByIds(fileIds);
        Map<Long, FileInfo> byId = new HashMap<>();
        for (FileInfo file : files) {
            byId.put(file.getId(), file);
        }
        List<ZipItem> items = new ArrayList<>(fileIds.size());
        Set<Long> seen = new LinkedHashSet<>();
        for (Long id : fileIds) {
            if (!seen.add(id)) {
                continue;
            }
            FileInfo file = byId.get(id);
            if (file == null || !userId.equals(file.getUserId())) {
                throw new BusinessException(ResultCode.FILE_NOT_FOUND);
            }
            items.add(new ZipItem(file.getName(), file.getObjectKey()));
        }
        zipService.writeZip(items, outputStream);
    }

    /**
     * 递归收集文件夹子树：以根文件夹名为 ZIP 顶层目录，保留子目录层级。
     * 使用物化路径一次取子树，再一次性按 folder_id 取文件，避免逐目录查询。
     */
    List<ZipItem> collectFolderItems(Long userId, Folder root) {
        List<Folder> folders = folderMapper.selectAnyByPathPrefix(userId, root.getPath());
        Map<Long, String> relative = ZipSupport.relativePaths(root, folders);
        List<FileInfo> files = fileInfoMapper.selectList(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .in(FileInfo::getFolderId, relative.keySet()));
        List<ZipItem> items = new ArrayList<>(files.size());
        for (FileInfo file : files) {
            String sub = relative.getOrDefault(file.getFolderId(), "");
            String path = sub.isEmpty()
                    ? root.getName() + "/" + file.getName()
                    : root.getName() + "/" + sub + "/" + file.getName();
            items.add(new ZipItem(path, file.getObjectKey()));
        }
        return items;
    }

    private Folder requireFolder(Long userId, Long folderId) {
        Folder folder = folderMapper.selectById(folderId);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
        return folder;
    }
}