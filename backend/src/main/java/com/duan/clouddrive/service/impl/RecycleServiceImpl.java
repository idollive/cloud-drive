package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.dto.RestoreRequest;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.entity.ShareLink;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.ShareLinkMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FileTagRelMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.RecycleService;
import com.duan.clouddrive.service.StorageGcService;
import com.duan.clouddrive.vo.RecycleItemVO;
import com.duan.clouddrive.vo.RecycleRowVO;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecycleServiceImpl implements RecycleService {

    private final FileInfoMapper fileInfoMapper;
    private final FolderMapper folderMapper;
    private final ShareLinkMapper shareLinkMapper;
    private final SysUserMapper sysUserMapper;
    private final OperationLogService operationLogService;
    private final FileVersionMapper fileVersionMapper;
    private final FileTagRelMapper fileTagRelMapper;
    private final StorageGcService storageGcService;
    private final AppProperties appProperties;

    @Override
    public PageResult<RecycleItemVO> list(int page, int size) {
        Long userId = SecurityUtils.currentUserId();
        int safeSize = size <= 0 ? 10 : Math.min(size, 100);
        int safePage = Math.max(page, 1);
        // TD4：文件与文件夹在数据库层 UNION ALL 后直接分页（count 由 MyBatis-Plus 分页插件生成），
        // 不再把回收站全量记录查回内存合并排序。
        IPage<RecycleRowVO> rows = fileInfoMapper.selectRecyclePage(new Page<>(safePage, safeSize), userId);
        List<RecycleItemVO> items = rows.getRecords().stream()
                .map(row -> new RecycleItemVO(row.getFileId(), row.getType(), row.getName(),
                        row.getSize(), row.getFolderId(), row.getDeletedTime()))
                .collect(Collectors.toList());
        return PageResult.of(items, rows.getTotal(), safePage, safeSize);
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
            } else if ("share".equals(request.getType())) {
                restoreShare(userId, id);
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
            } else if ("share".equals(request.getType())) {
                purgeShare(userId, id);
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
        for (ShareLink share : shareLinkMapper.selectAllDeleted(userId)) {
            purgeShare(userId, share.getId());
        }
    }

    @Override
    @Scheduled(cron = "${app.recycle.cleanup-cron:0 0 4 * * *}")
    @Transactional(rollbackFor = Exception.class)
    public void scheduledCleanup() {
        if (appProperties.getRecycle().isCleanupEnabled()) {
            cleanupExpired();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int cleanupExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(Math.max(appProperties.getRecycle().getRetentionDays(), 1));
        int cleaned = 0;
        // 先处理目录；父目录已连带清理子项时，后续候选按不存在跳过，避免重复扣配额。
        for (Folder folder : folderMapper.selectExpired(cutoff)) {
            try {
                purgeFolder(folder.getUserId(), folder.getId());
                cleaned++;
                operationLogService.record(folder.getUserId(), "recycle", "auto_purge", "folder", folder.getId(),
                        "回收站保留期到期自动清理");
            } catch (BusinessException e) {
                if (e.getResultCode() != ResultCode.FOLDER_NOT_FOUND) {
                    throw e;
                }
            }
        }
        for (FileInfo candidate : fileInfoMapper.selectExpired(cutoff)) {
            FileInfo current = fileInfoMapper.selectAnyById(candidate.getId(), candidate.getUserId());
            if (current == null || current.getIsDeleted() == null || current.getIsDeleted() == 0
                    || current.getDeletedTime() == null || !current.getDeletedTime().isBefore(cutoff)) {
                continue;
            }
            purgeFileRecord(current.getUserId(), current);
            cleaned++;
            operationLogService.record(current.getUserId(), "recycle", "auto_purge", "file", current.getId(),
                    "回收站保留期到期自动清理");
        }
        return cleaned;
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
        // 先删除版本快照与标签关联，再删文件行；对象由统一 GC 在事务提交后按全引用判断。
        fileVersionMapper.deleteByFileId(file.getId());
        fileTagRelMapper.deleteByFileId(file.getId());
        fileInfoMapper.physicalDelete(file.getId(), userId);
        if (file.getSize() != null && file.getSize() > 0) {
            sysUserMapper.decreaseUsedBytes(userId, file.getSize());
        }
        storageGcService.deleteIfUnreferenced(file.getObjectKey());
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

    private void restoreShare(Long userId, Long id) {
        ShareLink share = shareLinkMapper.selectAnyById(id, userId);
        if (share == null || share.getIsDeleted() == null || share.getIsDeleted() == 0) {
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        shareLinkMapper.restore(id, userId);
    }

    private void purgeShare(Long userId, Long id) {
        ShareLink share = shareLinkMapper.selectAnyById(id, userId);
        if (share == null || share.getIsDeleted() == null || share.getIsDeleted() == 0) {
            // 彻底删除只接受回收站中的分享记录，避免客户端传入活跃分享 id 直接物理删除。
            throw new BusinessException(ResultCode.SHARE_NOT_FOUND);
        }
        shareLinkMapper.physicalDelete(id, userId);
    }
}
