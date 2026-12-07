package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileTagRel;
import com.duan.clouddrive.entity.FileVersion;
import com.duan.clouddrive.entity.Folder;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileTagMapper;
import com.duan.clouddrive.mapper.FileTagRelMapper;
import com.duan.clouddrive.mapper.FileVersionMapper;
import com.duan.clouddrive.mapper.FolderMapper;
import com.duan.clouddrive.mapper.SysUserMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.FileService;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.vo.FilePreviewVO;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.TagVO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FileServiceImpl implements FileService {

    private static final Set<String> SORTABLE = Set.of("name", "size", "createTime", "updateTime");

    private final FileInfoMapper fileInfoMapper;
    private final FolderMapper folderMapper;
    private final OperationLogService operationLogService;
    private final StorageService storageService;
    private final FileVersionMapper fileVersionMapper;
    private final FileTagMapper fileTagMapper;
    private final FileTagRelMapper fileTagRelMapper;
    private final SysUserMapper sysUserMapper;

    @Override
    public PageResult<FileVO> list(Long folderId, String keyword, int page, int size, String sort, String order) {
        Long userId = SecurityUtils.currentUserId();
        long folder = folderId == null ? 0L : folderId;
        checkFolder(userId, folder);
        String sortField = SORTABLE.contains(sort) ? sort : "createTime";
        boolean asc = "asc".equalsIgnoreCase(order);
        var wrapper = Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getFolderId, folder)
                .like(StringUtils.hasText(keyword), FileInfo::getName, keyword);
        switch (sortField) {
            case "name" -> wrapper.orderBy(true, asc, FileInfo::getName);
            case "size" -> wrapper.orderBy(true, asc, FileInfo::getSize);
            case "updateTime" -> wrapper.orderBy(true, asc, FileInfo::getUpdateTime);
            default -> wrapper.orderBy(true, asc, FileInfo::getCreateTime);
        }
        IPage<FileInfo> result = fileInfoMapper.selectPage(new Page<>(page, size), wrapper);
        List<FileVO> records = result.getRecords().stream().map(FileVO::from).collect(Collectors.toList());
        return PageResult.of(records, result.getTotal(), page, size);
    }

    @Override
    public FileVO detail(Long id) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        FileVO vo = FileVO.from(file);
        Long versionCount = fileVersionMapper.selectCount(
                Wrappers.<FileVersion>lambdaQuery().eq(FileVersion::getFileId, id));
        vo.setVersionCount(versionCount == null ? 0 : versionCount.intValue());
        List<Long> tagIds = fileTagRelMapper.selectList(
                        Wrappers.<FileTagRel>lambdaQuery().eq(FileTagRel::getFileId, id))
                .stream().map(FileTagRel::getTagId).collect(Collectors.toList());
        if (!tagIds.isEmpty()) {
            vo.setTags(fileTagMapper.selectByIds(tagIds).stream().map(TagVO::from).collect(Collectors.toList()));
        }
        return vo;
    }

    @Override
    public FileVO rename(Long id, String name) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        String normalized = normalizeName(name);
        ensureNameAvailable(userId, file.getFolderId(), normalized, file.getId());
        file.setName(normalized);
        file.setExt(extOf(normalized));
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.updateById(file);
        operationLogService.record(userId, "file", "rename", "file", id, "重命名文件:" + normalized);
        return FileVO.from(file);
    }

    @Override
    public FileVO move(Long id, Long folderId) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        long target = folderId == null ? 0L : folderId;
        checkFolder(userId, target);
        if (target == file.getFolderId()) {
            return FileVO.from(file);
        }
        ensureNameAvailable(userId, target, file.getName(), file.getId());
        file.setFolderId(target);
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.updateById(file);
        operationLogService.record(userId, "file", "move", "file", id, "移动到文件夹:" + target);
        return FileVO.from(file);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public FileVO copy(Long id, Long folderId) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo source = requireFile(userId, id);
        long target = folderId == null ? 0L : folderId;
        checkFolder(userId, target);
        String name = uniqueCopyName(userId, target, source.getName());
        FileInfo file = new FileInfo();
        file.setUserId(userId);
        file.setFolderId(target);
        file.setName(name);
        file.setExt(extOf(name));
        file.setSize(source.getSize());
        file.setSha256(source.getSha256());
        file.setObjectKey(source.getObjectKey());
        file.setMimeType(source.getMimeType());
        file.setCurrentVersion(1);
        file.setCreateTime(LocalDateTime.now());
        file.setUpdateTime(LocalDateTime.now());
        fileInfoMapper.insert(file);
        // 副本是独立逻辑文件，与秒传一致按完整大小占用配额；不足则整笔回滚。
        long size = source.getSize() == null ? 0L : source.getSize();
        if (size > 0 && sysUserMapper.increaseUsedBytesWithinQuota(userId, size) == 0) {
            throw new BusinessException(ResultCode.QUOTA_EXCEEDED);
        }
        FileVersion version = new FileVersion();
        version.setFileId(file.getId());
        version.setVersionNo(1);
        version.setObjectKey(file.getObjectKey());
        version.setSize(file.getSize());
        version.setSha256(file.getSha256());
        version.setRemark("复制自文件 " + id);
        version.setCreateTime(LocalDateTime.now());
        fileVersionMapper.insert(version);
        operationLogService.record(userId, "file", "copy", "file", file.getId(), "复制文件:" + name);
        return FileVO.from(file);
    }

    /** 生成不与目标目录既有文件冲突的副本名：a.txt -> a - 副本.txt -> a - 副本(2).txt。 */
    private String uniqueCopyName(Long userId, long folderId, String sourceName) {
        int dot = sourceName.lastIndexOf('.');
        String base = dot > 0 ? sourceName.substring(0, dot) : sourceName;
        String ext = dot > 0 ? sourceName.substring(dot) : "";
        String candidate = base + " - 副本" + ext;
        int seq = 2;
        while (fileInfoMapper.selectCount(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getFolderId, folderId)
                .eq(FileInfo::getName, candidate)) > 0) {
            candidate = base + " - 副本(" + seq + ")" + ext;
            seq++;
        }
        return candidate;
    }

    @Override
    public void delete(Long id) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        fileInfoMapper.update(null, Wrappers.<FileInfo>lambdaUpdate()
                .eq(FileInfo::getId, id)
                .eq(FileInfo::getUserId, userId)
                .set(FileInfo::getIsDeleted, 1)
                .set(FileInfo::getDeletedTime, LocalDateTime.now())
                .set(FileInfo::getUpdateTime, LocalDateTime.now()));
        operationLogService.record(userId, "file", "delete", "file", id, "删除文件:" + file.getName());
    }

    @Override
    public String downloadUrl(Long id) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        return storageService.presignGetUrl(file.getObjectKey(), java.time.Duration.ofMinutes(5), file.getName());
    }

    @Override
    public FilePreviewVO previewUrl(Long id) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        String url = storageService.presignInlineUrl(file.getObjectKey(), java.time.Duration.ofMinutes(5), file.getName());
        return FilePreviewVO.of(url, file.getName(), file.getMimeType(), 300, previewable(file.getExt()));
    }

    @Override
    public void writePreviewContent(Long id, HttpServletResponse response) throws IOException {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = requireFile(userId, id);
        response.setContentType(previewContentType(file));
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "inline");
        // 预览内容随编辑保存而变化，必须禁止浏览器缓存，避免保存后仍读到旧内容。
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate");
        response.setHeader(HttpHeaders.PRAGMA, "no-cache");
        try (InputStream in = storageService.getObject(file.getObjectKey())) {
            in.transferTo(response.getOutputStream());
        }
    }

    /** 预览内容类型：优先用上传记录的 MIME，其次按扩展名兜底并补齐 UTF-8。 */
    private String previewContentType(FileInfo file) {
        String mime = file.getMimeType();
        if (StringUtils.hasText(mime) && !"application/octet-stream".equalsIgnoreCase(mime)) {
            return mime.startsWith("text/") ? mime + ";charset=UTF-8" : mime;
        }
        String ext = file.getExt() == null ? "" : file.getExt().toLowerCase();
        return switch (ext) {
            case "md" -> "text/markdown;charset=UTF-8";
            case "txt" -> "text/plain;charset=UTF-8";
            case "csv" -> "text/csv;charset=UTF-8";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "svg" -> "image/svg+xml";
            default -> "application/octet-stream";
        };
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int batchDelete(List<Long> fileIds) {
        for (Long id : fileIds) {
            delete(id);
        }
        return fileIds.size();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int batchMove(List<Long> fileIds, Long folderId) {
        for (Long id : fileIds) {
            move(id, folderId);
        }
        return fileIds.size();
    }

    /** 浏览器可直接内联展示的类型；其余走下载或提示不支持。 */
    private boolean previewable(String ext) {
        if (ext == null) {
            return false;
        }
        return Set.of("png", "jpg", "jpeg", "gif", "webp", "bmp", "svg", "avif", "pdf", "mp4", "mp3", "txt", "md", "csv", "docx")
                .contains(ext.toLowerCase());
    }

    private FileInfo requireFile(Long userId, Long id) {
        FileInfo file = fileInfoMapper.selectById(id);
        if (file == null || !userId.equals(file.getUserId())) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        return file;
    }

    private void checkFolder(Long userId, long folderId) {
        if (folderId == 0L) {
            return;
        }
        Folder folder = folderMapper.selectById(folderId);
        if (folder == null || !userId.equals(folder.getUserId())) {
            throw new BusinessException(ResultCode.FOLDER_NOT_FOUND);
        }
    }

    private void ensureNameAvailable(Long userId, Long folderId, String name, Long excludeId) {
        Long count = fileInfoMapper.selectCount(Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .eq(FileInfo::getFolderId, folderId)
                .eq(FileInfo::getName, name)
                .ne(excludeId != null, FileInfo::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.FILE_NAME_EXISTS);
        }
    }

    private String normalizeName(String name) {
        String trimmed = StringUtils.trimWhitespace(name);
        if (!StringUtils.hasText(trimmed)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "文件名称不能为空");
        }
        return trimmed;
    }

    private String extOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 && dot < name.length() - 1 ? name.substring(dot + 1).toLowerCase() : "";
    }
}