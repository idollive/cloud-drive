package com.duan.clouddrive.service.support;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 文件类型组 → 扩展名映射，管理端下钻与用户检索共用，保证与 docs/15 的类型分布口径一致。
 */
public final class FileCategorySupport {

    /** 支持在线编辑（内容保存/编辑会话）的文本类型，与在线创建口径一致。 */
    public static final List<String> EDITABLE_EXTS = List.of("md", "txt", "csv");

    private static final Map<String, List<String>> CATEGORY_EXTS = Map.of(
            "图片", List.of("jpg", "jpeg", "png", "gif", "webp", "bmp", "svg", "heic"),
            "视频", List.of("mp4", "mov", "avi", "mkv", "webm", "flv", "wmv"),
            "音频", List.of("mp3", "wav", "flac", "aac", "ogg", "m4a"),
            "文档", List.of("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md",
                    "csv", "json", "xml", "html", "htm", "rtf"),
            "压缩包", List.of("zip", "rar", "7z", "tar", "gz", "bz2", "xz"),
            "程序", List.of("exe", "msi", "dmg", "pkg", "apk", "deb", "rpm")
    );
    public static final List<String> ALL_KNOWN_EXTS = CATEGORY_EXTS.values().stream()
            .flatMap(List::stream).distinct().toList();

    private FileCategorySupport() {
    }

    /** 返回包含的扩展名；null 表示不按类型过滤，空列表表示未知类型（应返回空结果）。 */
    public static List<String> extsFor(String category) {
        if (category == null || category.isBlank() || "其他".equals(category.trim())) {
            return null;
        }
        return CATEGORY_EXTS.getOrDefault(category.trim(), List.of());
    }

    /** 「其他」用排除已知扩展名实现。 */
    public static List<String> excludeFor(String category) {
        return category != null && "其他".equals(category.trim()) ? ALL_KNOWN_EXTS : null;
    }

    /** 该扩展名是否支持在线编辑（md/txt/csv）；ext 为空或 null 返回 false。 */
    public static boolean isEditable(String ext) {
        return ext != null && EDITABLE_EXTS.contains(ext.trim().toLowerCase(Locale.ROOT));
    }
}