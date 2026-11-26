package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.net.URLConnection;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** 上传类型服务端白名单；前端 accept 只用于交互，不作为安全边界。 */
@Component
@RequiredArgsConstructor
public class UploadPolicy {

    private final AppProperties appProperties;

    public void validate(String fileName, String declaredContentType) {
        String extension = extensionOf(fileName);
        Set<String> extensions = normalized(appProperties.getUpload().getAllowedExtensions());
        if (extension == null || !extensions.contains(extension)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的文件扩展名");
        }
        String mime = declaredContentType;
        if (!StringUtils.hasText(mime)) {
            mime = URLConnection.guessContentTypeFromName(fileName);
        }
        if (!StringUtils.hasText(mime)) {
            mime = "application/octet-stream";
        }
        // multipart Content-Type 可能带 charset 参数，白名单只比较媒体类型本体。
        mime = mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        if (!normalized(appProperties.getUpload().getAllowedMimeTypes()).contains(mime)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "不支持的文件 MIME 类型");
        }
    }

    private String extensionOf(String fileName) {
        if (!StringUtils.hasText(fileName)) {
            return null;
        }
        String name = fileName.trim();
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) {
            return null;
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private Set<String> normalized(java.util.Collection<String> values) {
        if (values == null) {
            return Set.of();
        }
        return values.stream().filter(StringUtils::hasText)
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }
}
