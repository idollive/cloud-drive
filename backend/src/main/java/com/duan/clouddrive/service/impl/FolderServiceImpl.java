package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.dto.CreateFolderRequest;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.FolderService;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.vo.BreadcrumbVO;
import com.duan.clouddrive.vo.FolderVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class FolderServiceImpl implements FolderService {

    private static final Long ROOT_ID = 0L;
    private static final String ROOT_PATH = "/";

    private final FolderMapper folderMapper;
    private final FileInfoMapper fileInfoMapper;
    private final OperationLogService operationLogService;

    @Override
    public List<FolderVO> tree() {
        Long userId = SecurityUtils.currentUserId();
        List<Folder> folders = folderMapper.selectList(Wrappers.<Folder>lambdaQuery()
                .eq(Folder::getUserId, userId)
                .orderByAsc(Folder::getId));
        Map<Long, FolderVO> nodes = new LinkedHashMap<>();
        for (Folder folder : folders) {
            nodes.put(folder.getId(), FolderVO.from(folder));
        }
        List<FolderVO> roots = new ArrayList<>();
        for (Folder folder : folders) {
            FolderVO node = nodes.get(folder.getId());
            FolderVO parent = nodes.get(folder.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    @Override
    public List<BreadcrumbVO> breadcrumb(Long folderId) {
        Long userId = SecurityUtils.currentUserId();
        List<BreadcrumbVO> chain = new ArrayList<>();
        Long current = folderId == null ? ROOT_ID : folderId;
        int guard = 0;
        while (current != null && current != 0 && guard++ < 100) {
            Folder folder = requireFolder(current);
            checkOwner(userId, folder);
            chain.add(new BreadcrumbVO(folder.getId(), folder.getName()));
            current = folder.getParentId();
        }
        chain.add(new BreadcrumbVO(ROOT_ID, "我的文件"));
        Collections.reverse(chain);
        return chain;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FolderVO create(CreateFolderRequest request) {
        Long userId = SecurityUtils.currentUserId();
        Long parentId = request.getParentId() == null ? ROOT_ID : request.getParentId();
        String name = normalizeName(request.getName());
        Folder parent = resolveParent(userId, parentId);
        ensureNameAvailable(userId, parentId, name, null);
        Folder folder = new Folder();
        folder.setUserId(userId);
        folder.setParentId(parent.getId());
        folder.setName(name);
        folder.setDepth(parent.getDepth() + 1);
        folder.setPath(parent.getPath());
        folder.setCreateTime(LocalDateTime.now());
        folder.setUpdateTime(LocalDateTime.now());
        folderMapper.insert(folder);
        folder.setPath(parent.getPath() + folder.getId() + "/");
        folderMapper.updateById(folder);
        operationLogService.record(userId, "folder", "create", "folder", folder.getId(), "新建文件夹:" + name);
        return FolderVO.from(folder);
    }

    @Override
    public FolderVO rename(Long id, String name) {
        Long userId = SecurityUtils.currentUserId();
        Folder folder = requireFolder(id);
        checkOwner(userId, folder);
        String normalized = normalizeName(name);
        ensureNameAvailable(userId, folder.getParentId(), normalized, folder.getId());
        folder.setName(normalized);
        folder.setUpdateTime(LocalDateTime.now());
        folderMapper.updateById(folder);
        operationLogService.record(userId, "folder", "rename", "folder", id, "重命名文件夹:" + normalized);
        return FolderVO.from(folder);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FolderVO move(Long id, Long targetParentId) {
        Long userId = SecurityUtils.currentUserId();
        Folder folder = requireFolder(id);
        checkOwner(userId, folder);
        Long parentId = targetParentId == null ? ROOT_ID : targetParentId;
        if (folder.getId().equals(parentId)) {
            throw new BusinessException(ResultCode.FOLDER_MOVE_INVALID);
        }
        Folder target = resolveParent(userId, parentId);
        if (target.getId().equals(folder.getParentId())) {
            return FolderVO.from(folder);
        }
        if (target.getId() != 0 && target.getPath().startsWith(folder.getPath())) {
            throw new BusinessException(ResultCode.FOLDER_MOVE_INVALID);
        }
        ensureNameAvailable(userId, target.getId(), folder.getName(), folder.getId());

        String oldPath = folder.getPath();
        String newPath = target.getPath() + folder.getId() + "/";
        int delta = target.getDepth() + 1 - folder.getDepth();
        folder.setParentId(target.getId());
        folder.setPath(newPath);
        folder.setDepth(target.getDepth() + 1);
        folder.setUpdateTime(LocalDateTime.now());
        folderMapper.updateById(folder);

        List<Folder> descendants = folderMapper.selectList(Wrappers.<Folder>lambdaQuery()
                .eq(Folder::getUserId, userId)
                .likeRight(Folder::getPath, oldPath)
                .ne(Folder::getId, folder.getId()));
        for (Folder descendant : descendants) {
            String suffix = descendant.getPath().substring(oldPath.length());
            descendant.setPath(newPath + suffix);
            descendant.setDepth(descendant.getDepth() + delta);
            descendant.setUpdateTime(LocalDateTime.now());
            folderMapper.updateById(descendant);
        }
        operationLogService.record(userId, "folder", "move", "folder", id, "移动到文件夹:" + target.getId());
        return FolderVO.from(folder);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long userId = SecurityUtils.currentUserId();
        Folder folder = requireFolder(id);
        checkOwner(userId, folder);
        LocalDateTime now = LocalDateTime.now();
        folderMapper.update(null, Wrappers.<Folder>lambdaUpdate()
                .eq(Folder::getUserId, userId)
                .eq(Folder::getIsDeleted, 0)
                .likeRight(Folder::getPath, folder.getPath())
                .set(Folder::getIsDeleted, 1)
                .set(Folder::getDeletedTime, now)
                .set(Folder::getUpdateTime, now));
        for (Folder item : folderMapper.selectAnyByPathPrefix(userId, folder.getPath())) {
            fileInfoMapper.deleteByFolder(userId, item.getId(), now);
        }
        operationLogService.record(userId, "folder", "delete", "folder", id, "删除文件夹:" + folder.getName());
    }

    private Folder requireFolder(Long id) {
        Folder folder = folderMapper.selectById(id);
        if (folder == null) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
        return folder;
    }

    private void checkOwner(Long userId, Folder folder) {
        if (!userId.equals(folder.getUserId())) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
    }

    private Folder resolveParent(Long userId, Long parentId) {
        if (parentId == null || parentId == 0) {
            Folder root = new Folder();
            root.setId(ROOT_ID);
            root.setParentId(0L);
            root.setName("我的文件");
            root.setPath(ROOT_PATH);
            root.setDepth(0);
            return root;
        }
        Folder parent = requireFolder(parentId);
        checkOwner(userId, parent);
        return parent;
    }

    private void ensureNameAvailable(Long userId, Long parentId, String name, Long excludeId) {
        Long count = folderMapper.selectCount(Wrappers.<Folder>lambdaQuery()
                .eq(Folder::getUserId, userId)
                .eq(Folder::getParentId, parentId)
                .eq(Folder::getName, name)
                .ne(excludeId != null, Folder::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.FOLDER_NAME_EXISTS);
        }
    }

    private String normalizeName(String name) {
        String trimmed = StringUtils.trimWhitespace(name);
        if (!StringUtils.hasText(trimmed)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "文件夹名称不能为空");
        }
        return trimmed;
    }
}