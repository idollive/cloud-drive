package com.duan.clouddrive.service.impl;

import com.duan.clouddrive.common.BusinessException;
import com.duan.clouddrive.common.ResultCode;
import com.duan.clouddrive.config.AppProperties;
import com.duan.clouddrive.service.StorageService;
import com.duan.clouddrive.service.StorageObjectInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.Delete;
import software.amazon.awssdk.services.s3.model.DeleteObjectsRequest;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.ObjectIdentifier;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest.Builder;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StorageServiceImpl implements StorageService {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final AppProperties appProperties;

    private String bucket() {
        return appProperties.getStorage().getBucket();
    }

    @Override
    public void putObject(String key, InputStream stream, long size, String contentType) {
        try {
            PutObjectRequest request = PutObjectRequest.builder()
                    .bucket(bucket())
                    .key(key)
                    .contentType(contentType)
                    .contentLength(size)
                    .build();
            s3Client.putObject(request, RequestBody.fromInputStream(stream, size));
        } catch (SdkException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    @Override
    public InputStream getObject(String key) {
        try {
            return s3Client.getObject(GetObjectRequest.builder().bucket(bucket()).key(key).build());
        } catch (SdkException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    @Override
    public boolean exists(String key) {
        try {
            s3Client.headObject(HeadObjectRequest.builder().bucket(bucket()).key(key).build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        } catch (SdkException e) {
            if (e instanceof S3Exception s3 && s3.statusCode() == 404) {
                return false;
            }
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    @Override
    public List<StorageObjectInfo> listObjects() {
        try {
            return s3Client.listObjectsV2Paginator(builder -> builder.bucket(bucket()))
                    .stream()
                    .flatMap(response -> response.contents().stream())
                    .map(object -> new StorageObjectInfo(object.key(), object.lastModified()))
                    .toList();
        } catch (SdkException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    @Override
    public String presignGetUrl(String key, Duration ttl, String fileName) {
        return presign(key, ttl, contentDisposition(fileName));
    }

    @Override
    public String presignInlineUrl(String key, Duration ttl, String fileName) {
        return presign(key, ttl, inlineContentDisposition(fileName));
    }

    private String presign(String key, Duration ttl, String disposition) {
        try {
            GetObjectRequest objectRequest = GetObjectRequest.builder()
                    .bucket(bucket())
                    .key(key)
                    .responseContentDisposition(disposition)
                    .build();
            Builder presign = GetObjectPresignRequest.builder().signatureDuration(ttl).getObjectRequest(objectRequest);
            return s3Presigner.presignGetObject(presign.build()).url().toString();
        } catch (RuntimeException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    @Override
    public void copyObject(String sourceKey, String destinationKey, long size, String contentType) {
        try (InputStream stream = getObject(sourceKey)) {
            putObject(destinationKey, stream, size, contentType);
        } catch (IOException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    /** 内联预览：浏览器直接展示（图片/PDF/文本），不触发下载。 */
    private String inlineContentDisposition(String fileName) {
        String name = (fileName == null || fileName.isBlank()) ? "preview" : fileName;
        return "inline; " + encodeDisposition(name);
    }

    /** 同时给出 ASCII 兜底名与 RFC 5987 的 UTF-8 名，避免中文/空格被截断。 */
    private String contentDisposition(String fileName) {
        String name = (fileName == null || fileName.isBlank()) ? "download" : fileName;
        return "attachment; " + encodeDisposition(name);
    }

    private String encodeDisposition(String name) {
        String ascii = name.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "_");
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return "filename=\"" + ascii + "\"; filename*=UTF-8''" + encoded;
    }

    @Override
    public void delete(String key) {
        try {
            s3Client.deleteObject(builder -> builder.bucket(bucket()).key(key));
        } catch (SdkException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }

    @Override
    public void deleteAll(List<String> keys) {
        if (keys == null || keys.isEmpty()) {
            return;
        }
        try {
            List<ObjectIdentifier> objects = keys.stream()
                    .map(key -> ObjectIdentifier.builder().key(key).build())
                    .toList();
            s3Client.deleteObjects(DeleteObjectsRequest.builder()
                    .bucket(bucket())
                    .delete(Delete.builder().objects(objects).build())
                    .build());
        } catch (SdkException e) {
            throw new BusinessException(ResultCode.STORAGE_ERROR);
        }
    }
}