package com.duan.clouddrive.service;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.entity.Folder;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * ZIP 流式打包工具：H1 文件夹打包下载与 H2 批量下载共用。
 * 路径做穿越清洗与重名去重，内容经 {@link StorageService#getObject(String)} 流式写入，不整包入内存。
 */
public final class ZipSupport {

    private ZipSupport() {
    }

    public static void write(List<ZipItem> items, StorageService storageService, OutputStream outputStream) {
        Set<String> used = new HashSet<>();
        try (ZipOutputStream zip = new ZipOutputStream(outputStream, StandardCharsets.UTF_8)) {
            for (ZipItem item : items) {
                String path = uniquePath(sanitize(item.path()), used);
                zip.putNextEntry(new ZipEntry(path));
                try (InputStream input = storageService.getObject(item.objectKey())) {
                    input.transferTo(zip);
                }
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    /** 去掉绝对路径、`.`、`..` 与空段，避免 ZIP 路径穿越。 */
    static String sanitize(String raw) {
        String value = raw == null ? "" : raw.replace('\\', '/').trim();
        List<String> parts = new ArrayList<>();
        for (String part : value.split("/")) {
            if (part.isEmpty() || ".".equals(part) || "..".equals(part)) {
                continue;
            }
            parts.add(part.replace("\u0000", ""));
        }
        return parts.isEmpty() ? "file" : String.join("/", parts);
    }

    /**
     * 计算子树内各文件夹相对根目录的**名称路径**（如 `子目录/孙目录`）。
     * 物化 path 里存的是 ID，不能直接用于 ZIP 展示，必须按 parent 链回溯文件夹名。
     */
    public static Map<Long, String> relativePaths(Folder root, List<Folder> folders) {
        Map<Long, Folder> active = new HashMap<>();
        for (Folder folder : folders) {
            if (!Integer.valueOf(1).equals(folder.getIsDeleted())) {
                active.put(folder.getId(), folder);
            }
        }
        active.putIfAbsent(root.getId(), root);
        Map<Long, String> result = new HashMap<>();
        for (Long id : active.keySet()) {
            result.put(id, namePath(root, active.get(id), active));
        }
        return result;
    }

    private static String namePath(Folder root, Folder folder, Map<Long, Folder> byId) {
        Deque<String> names = new ArrayDeque<>();
        Folder current = folder;
        int guard = 0;
        while (current != null && !current.getId().equals(root.getId()) && guard++ < 100) {
            names.addFirst(current.getName());
            current = byId.get(current.getParentId());
        }
        return String.join("/", names);
    }

    /** 同名文件追加 ` (2)`、` (3)`，避免 ZIP 条目覆盖。 */
    static String uniquePath(String path, Set<String> used) {
        if (used.add(path)) {
            return path;
        }
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        String base = path;
        String ext = "";
        if (dot > slash) {
            base = path.substring(0, dot);
            ext = path.substring(dot);
        }
        int seq = 2;
        String candidate;
        do {
            candidate = base + " (" + seq + ")" + ext;
            seq++;
        } while (!used.add(candidate));
        return candidate;
    }
}