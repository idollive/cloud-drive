package com.duan.clouddrive.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.dto.CreateTagRequest;
import com.duan.clouddrive.dto.SetFileTagsRequest;
import com.duan.clouddrive.dto.UpdateTagRequest;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.entity.FileTag;
import com.duan.clouddrive.entity.FileTagRel;
import com.duan.clouddrive.mapper.FileInfoMapper;
import com.duan.clouddrive.mapper.FileTagMapper;
import com.duan.clouddrive.mapper.FileTagRelMapper;
import com.duan.clouddrive.security.SecurityUtils;
import com.duan.clouddrive.service.OperationLogService;
import com.duan.clouddrive.service.TagService;
import com.duan.clouddrive.service.support.FileCategorySupport;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.TagVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 标签与检索实现（C5）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TagServiceImpl implements TagService {

    /** 单用户标签数量上限（FR-06）。 */
    private static final int MAX_TAGS = 50;
    /** 单个文件标签数量上限（FR-06）。 */
    private static final int MAX_FILE_TAGS = 10;
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final FileTagMapper fileTagMapper;
    private final FileTagRelMapper fileTagRelMapper;
    private final FileInfoMapper fileInfoMapper;
    private final OperationLogService operationLogService;

    @Override
    public List<TagVO> list() {
        Long userId = SecurityUtils.currentUserId();
        List<FileTag> tags = fileTagMapper.selectList(Wrappers.<FileTag>lambdaQuery()
                .eq(FileTag::getUserId, userId)
                .orderByAsc(FileTag::getCreateTime)
                .orderByAsc(FileTag::getId));
        if (tags.isEmpty()) {
            return List.of();
        }
        List<Long> ids = tags.stream().map(FileTag::getId).collect(Collectors.toList());
        Map<Long, Long> countMap = fileTagMapper.countFilesByTagIds(userId, ids).stream()
                .collect(Collectors.toMap(FileTagMapper.TagFileCount::getTagId,
                        FileTagMapper.TagFileCount::getFileCount));
        return tags.stream()
                .map(tag -> toVO(tag, countMap.getOrDefault(tag.getId(), 0L).intValue()))
                .collect(Collectors.toList());
    }

    @Override
    public TagVO create(CreateTagRequest request) {
        Long userId = SecurityUtils.currentUserId();
        String name = normalizeName(request.getName());
        Long count = fileTagMapper.selectCount(Wrappers.<FileTag>lambdaQuery()
                .eq(FileTag::getUserId, userId));
        if (count != null && count >= MAX_TAGS) {
            throw new BusinessException(ResultCode.TAG_LIMIT_EXCEEDED);
        }
        ensureNameAvailable(userId, name, null);
        FileTag tag = new FileTag();
        tag.setUserId(userId);
        tag.setName(name);
        tag.setColor(normalizeColor(request.getColor()));
        tag.setCreateTime(LocalDateTime.now());
        try {
            fileTagMapper.insert(tag);
        } catch (DuplicateKeyException e) {
            // 并发创建同名标签命中唯一键 uk_file_tag，按业务错误返回
            throw new BusinessException(ResultCode.TAG_NAME_EXISTS);
        }
        operationLogService.record(userId, "tag", "create", "tag", tag.getId(), "新建标签:" + name);
        return toVO(tag, 0);
    }

    @Override
    public TagVO update(Long id, UpdateTagRequest request) {
        Long userId = SecurityUtils.currentUserId();
        FileTag tag = requireTag(userId, id);
        String name = request.getName() == null ? null : request.getName().trim();
        if (StringUtils.hasText(name)) {
            ensureNameAvailable(userId, name, id);
            tag.setName(name);
        }
        if (request.getColor() != null) {
            tag.setColor(normalizeColor(request.getColor()));
        }
        try {
            fileTagMapper.updateById(tag);
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ResultCode.TAG_NAME_EXISTS);
        }
        operationLogService.record(userId, "tag", "update", "tag", id, "编辑标签:" + tag.getName());
        return toVO(tag, 0);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Long userId = SecurityUtils.currentUserId();
        FileTag tag = requireTag(userId, id);
        fileTagRelMapper.delete(Wrappers.<FileTagRel>lambdaQuery().eq(FileTagRel::getTagId, id));
        fileTagMapper.deleteById(id);
        operationLogService.record(userId, "tag", "delete", "tag", id, "删除标签:" + tag.getName());
    }

    @Override
    @Transactional
    public List<TagVO> setFileTags(Long fileId, SetFileTagsRequest request) {
        Long userId = SecurityUtils.currentUserId();
        FileInfo file = fileInfoMapper.selectById(fileId);
        if (file == null || !userId.equals(file.getUserId())) {
            throw new BusinessException(ResultCode.FILE_NOT_FOUND);
        }
        LinkedHashSet<Long> distinct = request.getTagIds().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (distinct.size() > MAX_FILE_TAGS) {
            throw new BusinessException(ResultCode.FILE_TAG_LIMIT_EXCEEDED);
        }
        List<FileTag> tags = distinct.isEmpty() ? List.of() : fileTagMapper.selectBatchIds(distinct);
        if (tags.size() != distinct.size()) {
            throw new BusinessException(ResultCode.TAG_NOT_FOUND);
        }
        for (FileTag tag : tags) {
            if (!userId.equals(tag.getUserId())) {
                throw new BusinessException(ResultCode.TAG_NOT_FOUND);
            }
        }
        // 覆盖式：先删该文件所有关联再插入
        fileTagRelMapper.delete(Wrappers.<FileTagRel>lambdaQuery().eq(FileTagRel::getFileId, fileId));
        LocalDateTime now = LocalDateTime.now();
        for (Long tagId : distinct) {
            FileTagRel rel = new FileTagRel();
            rel.setFileId(fileId);
            rel.setTagId(tagId);
            rel.setCreateTime(now);
            fileTagRelMapper.insert(rel);
        }
        operationLogService.record(userId, "file", "tag", "file", fileId, "设置标签:" + distinct);
        return tags.stream()
                .sorted(Comparator.comparing(FileTag::getId))
                .map(TagVO::from)
                .collect(Collectors.toList());
    }

    @Override
    public PageResult<FileVO> search(String keyword, String type, String category, String startTime, String endTime,
                                     Long sizeMin, Long sizeMax, Long tagId, int page, int size) {
        Long userId = SecurityUtils.currentUserId();
        // 分页越界 clamp（docs/03 §10），不报 50000
        long current = Math.max(page, 1);
        long sizeLimit = size < 1 ? 10 : Math.min(size, 100);
        LocalDateTime start = parseTime(startTime, "startTime");
        LocalDateTime end = parseTime(endTime, "endTime");
        String extFilter = normalizeType(type);
        List<String> categoryExts = FileCategorySupport.extsFor(category);
        List<String> excludeExts = FileCategorySupport.excludeFor(category);
        if (tagId != null) {
            FileTag tag = fileTagMapper.selectById(tagId);
            if (tag == null || !userId.equals(tag.getUserId())) {
                throw new BusinessException(ResultCode.TAG_NOT_FOUND);
            }
        }
        var wrapper = Wrappers.<FileInfo>lambdaQuery()
                .eq(FileInfo::getUserId, userId)
                .like(StringUtils.hasText(keyword), FileInfo::getName, keyword == null ? null : keyword.trim())
                .ge(start != null, FileInfo::getCreateTime, start)
                .le(end != null, FileInfo::getCreateTime, end)
                .ge(sizeMin != null, FileInfo::getSize, sizeMin)
                .le(sizeMax != null, FileInfo::getSize, sizeMax)
                .apply(extFilter != null, "LOWER(ext) = {0}", extFilter)
                .apply(tagId != null, "id IN (SELECT file_id FROM file_tag_rel WHERE tag_id = {0})", tagId)
                .orderByDesc(FileInfo::getCreateTime)
                .orderByDesc(FileInfo::getId);
        if (categoryExts != null) {
            if (categoryExts.isEmpty()) {
                wrapper.apply("1 = 0");
            } else {
                wrapper.in(FileInfo::getExt, categoryExts);
            }
        }
        if (excludeExts != null) {
            wrapper.notIn(FileInfo::getExt, excludeExts);
        }
        IPage<FileInfo> result = fileInfoMapper.selectPage(new Page<>(current, sizeLimit), wrapper);
        List<FileVO> records = result.getRecords().stream().map(FileVO::from).collect(Collectors.toList());
        fillTags(records);
        return PageResult.of(records, result.getTotal(), current, sizeLimit);
    }

    /** 批量填充文件标签（避免 N+1）。 */
    private void fillTags(List<FileVO> files) {
        if (files.isEmpty()) {
            return;
        }
        List<Long> fileIds = files.stream().map(FileVO::getId).collect(Collectors.toList());
        List<FileTagRel> rels = fileTagRelMapper.selectList(Wrappers.<FileTagRel>lambdaQuery()
                .in(FileTagRel::getFileId, fileIds));
        if (rels.isEmpty()) {
            return;
        }
        Set<Long> tagIds = rels.stream().map(FileTagRel::getTagId).collect(Collectors.toSet());
        Map<Long, TagVO> tagMap = fileTagMapper.selectBatchIds(tagIds).stream()
                .collect(Collectors.toMap(FileTag::getId, TagVO::from));
        Map<Long, List<Long>> fileTagIds = new HashMap<>();
        for (FileTagRel rel : rels) {
            fileTagIds.computeIfAbsent(rel.getFileId(), k -> new ArrayList<>()).add(rel.getTagId());
        }
        for (FileVO file : files) {
            List<Long> ids = fileTagIds.get(file.getId());
            if (ids == null) {
                continue;
            }
            file.setTags(ids.stream()
                    .sorted()
                    .map(tagMap::get)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toList()));
        }
    }

    private LocalDateTime parseTime(String value, String field) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.trim(), TIME_FORMATTER);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, field + " 格式需为 yyyy-MM-dd HH:mm:ss");
        }
    }

    /** 类型条件：去掉前导点号并转小写，与 file_info.ext 存储保持一致。 */
    private String normalizeType(String type) {
        if (!StringUtils.hasText(type)) {
            return null;
        }
        String value = type.trim();
        if (value.startsWith(".")) {
            value = value.substring(1);
        }
        return value.isEmpty() ? null : value.toLowerCase(Locale.ROOT);
    }

    /** 组装 TagVO 并保证 fileCount 不为 null。 */
    private TagVO toVO(FileTag tag, int fileCount) {
        TagVO vo = TagVO.from(tag);
        vo.setFileCount(fileCount);
        return vo;
    }

    private FileTag requireTag(Long userId, Long id) {
        FileTag tag = fileTagMapper.selectById(id);
        if (tag == null || !userId.equals(tag.getUserId())) {
            // 跨用户标签按不存在处理，不泄露存在性
            throw new BusinessException(ResultCode.TAG_NOT_FOUND);
        }
        return tag;
    }

    private void ensureNameAvailable(Long userId, String name, Long excludeId) {
        Long count = fileTagMapper.selectCount(Wrappers.<FileTag>lambdaQuery()
                .eq(FileTag::getUserId, userId)
                .eq(FileTag::getName, name)
                .ne(excludeId != null, FileTag::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ResultCode.TAG_NAME_EXISTS);
        }
    }

    private String normalizeName(String name) {
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "标签名称不能为空");
        }
        if (trimmed.length() > 32) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "标签名称不能超过 32 个字符");
        }
        return trimmed;
    }

    private String normalizeColor(String color) {
        if (color == null) {
            return null;
        }
        String trimmed = color.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 16) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "标签颜色不能超过 16 个字符");
        }
        return trimmed;
    }
}
