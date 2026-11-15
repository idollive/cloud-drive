package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.dto.RestoreRequest;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.RecycleService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.vo.RecycleItemVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecycleServiceImpl implements RecycleService {

    private final FileInfoMapper fileInfoMapper;
    private final FolderMapper folderMapper;
    private final SysUserMapper sysUserMapper;
    private final OperationLogService operationLogService;
    private final StorageService storageService;

    @Override
    public PageResult<RecycleItemVO> list(int page, int size) {
        Long userId = SecurityUtils.currentUserId();
        List<RecycleItemVO> items = new ArrayList<>();
        for (FileInfo file : fileInfoMapper.selectAllDeleted(userId)) {
            items.add(new RecycleItemVO(file.getId(), "file", file.getName(), file.getSize(),
                    file.getFolderId(), file.getDeletedTime()));
        }
        for (Folder folder : folderMapper.selectAllDeleted(userId)) {
            items.add(new RecycleItemVO(folder.getId(), "folder", folder.getName(), null,
                    folder.getParentId(), folder.getDeletedTime()));
        }
        items.sort(Comparator.comparing(RecycleItemVO::getDeletedTime,
                Comparator.nullsLast(Comparator.reverseOrder())));
        int safeSize = size <= 0 ? 10 : Math.min(size, 100);
        int safePage = Math.max(page, 1);
        int from = Math.min((safePage - 1) * safeSize, items.size());
        int to = Math.max(from, Math.min(from + safeSize, items.size()));
        return PageResult.of(new ArrayList<>(items.subList(from, to)), items.size(), safePage, safeSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restore(RestoreRequest request) {
        Long userId = SecurityUtils.currentUserId();
        List<Long> ids = new ArrayList<>(request.getIds());
        if ("folder".equals(request.getType())) {
            // 父目录先恢复，子目录才能拿到有效的父 path/depth（批量勾选顺序由前端决定）。
            ids.sort(Comparator.comparingLong(id -> {
                Folder folder = folderMapper.selectAnyById(id, userId);
                return folder == null || folder.getDepth() == null ? Integer.MAX_VALUE : folder.getDepth();
            }));
        }
        for (Long id : ids) {
            if ("folder".equals(request.getType())) {
                restoreFolder(userId, id);
            } else {
                restoreFile(userId, id);
            }
        }
        operationLogService.record(userId, "recycle", "restore", request.getType(),
                null, "恢复 " + request.getIds().size() + " 项");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void purge(RestoreRequest request) {
        Long userId = SecurityUtils.currentUserId();
        for (Long id : request.getIds()) {
            if ("folder".equals(request.getType())) {
                purgeFolder(userId, id);
            } else {
                purgeFile(userId, id);
            }
        }
        operationLogService.record(userId, "recycle", "purge", request.getType(),
                null, "彻底删除 " + request.getIds().size() + " 项");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void empty() {
        Long userId = SecurityUtils.currentUserId();
        RestoreRequest request = new RestoreRequest();
        request.setType("file");
        request.setIds(fileInfoMapper.selectAllDeleted(userId).stream().map(FileInfo::getId).toList());
        if (!request.getIds().isEmpty()) {
            purge(request);
        }
        for (Folder folder : folderMapper.selectAllDeleted(userId)) {
            purgeFolder(userId, folder.getId());
        }
    }

    private void restoreFile(Long userId, Long id) {
        FileInfo file = fileInfoMapper.selectAnyById(id, userId);
        if (file == null || file.getIsDeleted() == null || file.getIsDeleted() == 0) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        Long folderId = file.getFolderId();
        Folder parent = folderId == null || folderId == 0 ? null : folderMapper.selectById(folderId);
        Long targetFolder = parent == null ? 0L : parent.getId();
        fileInfoMapper.restore(id, userId, targetFolder);
    }

    private void restoreFolder(Long userId, Long id) {
        Folder folder = folderMapper.selectAnyById(id, userId);
        if (folder == null || folder.getIsDeleted() == null || folder.getIsDeleted() == 0) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
        Folder parent = folder.getParentId() == null || folder.getParentId() == 0
                ? null : folderMapper.selectById(folder.getParentId());
        String parentPath = parent == null ? "/" : parent.getPath();
        int parentDepth = parent == null ? 0 : parent.getDepth();
        String oldPath = folder.getPath();
        String newPath = parentPath + folder.getId() + "/";
        int delta = parentDepth + 1 - folder.getDepth();
        Long parentId = parent == null ? 0L : parent.getId();
        folderMapper.restore(folder.getId(), userId, parentId, newPath, parentDepth + 1);
        restoreFolderChildren(userId, oldPath, newPath, delta, folder.getId());
        restoreFilesInFolder(userId, folder.getId(), folder.getId());
        List<Folder> descendants = folderMapper.selectAnyByPathPrefix(userId, newPath);
        for (Folder descendant : descendants) {
            restoreFilesInFolder(userId, descendant.getId(), descendant.getId());
        }
    }

    private void restoreFolderChildren(Long userId, String oldPath, String newPath, int delta, Long selfId) {
        for (Folder child : folderMapper.selectAnyByPathPrefix(userId, oldPath)) {
            if (child.getId().equals(selfId)) {
                continue;
            }
            if (child.getIsDeleted() == null || child.getIsDeleted() == 0) {
                // 只恢复本次删除操作标记的记录，避免顺带复活更早单独删除的同名子树。
                continue;
            }
            String suffix = child.getPath().substring(oldPath.length());
            folderMapper.restore(child.getId(), userId, child.getParentId(),
                    newPath + suffix, child.getDepth() + delta);
        }
    }

    private void restoreFilesInFolder(Long userId, Long folderId, Long targetFolderId) {
        for (FileInfo file : fileInfoMapper.selectDeletedByFolder(userId, folderId)) {
            fileInfoMapper.restore(file.getId(), userId, targetFolderId);
        }
    }

    private void purgeFile(Long userId, Long id) {
        FileInfo file = fileInfoMapper.selectAnyById(id, userId);
        if (file == null || file.getIsDeleted() == null || file.getIsDeleted() == 0) {
            // 彻底删除只接受回收站中的记录，避免客户端传入活跃文件 id 直接物理删除。
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        purgeFileRecord(userId, file);
    }

    private void purgeFileRecord(Long userId, FileInfo file) {
        fileInfoMapper.physicalDelete(file.getId(), userId);
        if (file.getSize() != null && file.getSize() > 0) {
            sysUserMapper.decreaseUsedBytes(userId, file.getSize());
        }
        if (file.getObjectKey() != null && fileInfoMapper.countAnyByObjectKey(file.getObjectKey()) == 0) {
            storageService.delete(file.getObjectKey());
        }
    }

    private void purgeFolder(Long userId, Long id) {
        Folder folder = folderMapper.selectAnyById(id, userId);
        if (folder == null || folder.getIsDeleted() == null || folder.getIsDeleted() == 0) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
        List<Folder> subtree = folderMapper.selectAnyByPathPrefix(userId, folder.getPath());
        for (Folder item : subtree) {
            // 子树内文件一并清理（含异常情况下仍为活跃状态的记录），避免 folder_id 悬空。
            for (FileInfo file : fileInfoMapper.selectAnyByFolder(userId, item.getId())) {
                purgeFileRecord(userId, file);
            }
            folderMapper.physicalDelete(item.getId(), userId);
        }
    }
}