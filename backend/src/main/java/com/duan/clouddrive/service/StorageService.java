package com.duan.clouddrive.service;

import java.io.InputStream;
import java.time.Duration;
import java.util.List;

/** 对象存储操作抽象（S3 协议，兼容 SeaweedFS）。 */
public interface StorageService {

    void putObject(String key, InputStream stream, long size, String contentType);

    InputStream getObject(String key);

    boolean exists(String key);

    /** 分页列举桶内对象，供每日 GC 做引用差集对账。 */
    List<StorageObjectInfo> listObjects();

    /** 生成带 Content-Disposition 文件名的下载签名 URL。 */
    String presignGetUrl(String key, Duration ttl, String fileName);

    /** 生成内联预览签名 URL（Content-Disposition: inline，浏览器直接展示）。 */
    String presignInlineUrl(String key, Duration ttl, String fileName);

    /** 流式复制对象（源与目标均为本桶对象键）。 */
    void copyObject(String sourceKey, String destinationKey, long size, String contentType);

    void delete(String key);

    void deleteAll(List<String> keys);
}
