package com.duan.clouddrive.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 应用自定义配置（application.yml 中 app.* 节点）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Storage storage = new Storage();
    private Quota quota = new Quota();
    private Chunk chunk = new Chunk();
    private Upload upload = new Upload();
    private Cors cors = new Cors();
    private Security security = new Security();
    private Share share = new Share();
    private Recycle recycle = new Recycle();

    @Data
    public static class Jwt {
        /** HS256 密钥，长度至少 32 字节 */
        private String secret;
        /** Token 有效期（分钟） */
        private long expireMinutes = 120;
    }

    @Data
    public static class Storage {
        private String endpoint;
        /** 客户端可达的 S3 地址（反代/容器网络下与 endpoint 不同），为空则沿用 endpoint */
        private String publicEndpoint;
        private String accessKey;
        private String secretKey;
        private String bucket = "cloud-drive";
        private String region = "us-east-1";
        /** 下载签名 URL 有效期（秒） */
        private int presignSeconds = 300;
        /** 是否开启每日孤儿对象 GC（生产默认关闭，人工确认后备份开启） */
        private boolean gcEnabled = true;
        /** 每日 GC 时间，默认 03:00 */
        private String gcCron = "0 0 3 * * *";
        /** 无引用对象保留宽限期（天），避免误删刚完成上传但元数据未落库的对象 */
        private int gcGraceDays = 7;
    }

    @Data
    public static class Quota {
        /** 新用户默认配额（字节） */
        private long defaultBytes = 5368709120L;
        /** 单文件大小上限（字节） */
        private long maxFileSize = 2147483648L;
    }

    @Data
    public static class Upload {
        /** 上传会话有效期（小时） */
        private int expireHours = 24;
        /** 服务端允许的扩展名（小写、不带点） */
        private List<String> allowedExtensions = new ArrayList<>(List.of(
                "doc", "docx", "xls", "xlsx", "ppt", "pptx", "pdf", "txt", "md", "csv", "zip",
                "png", "jpg", "jpeg", "gif", "webp", "mp4", "mp3"));
        /** 服务端允许的声明/推断 MIME 类型 */
        private List<String> allowedMimeTypes = new ArrayList<>(List.of(
                "application/octet-stream", "text/plain", "text/markdown", "text/csv", "application/csv",
                "application/pdf", "application/zip", "application/x-zip-compressed", "application/msword",
                "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                "image/png", "image/jpeg", "image/gif", "image/webp", "video/mp4", "audio/mpeg"));
    }

    @Data
    public static class Chunk {
        /** 默认分片大小（字节） */
        private int size = 5242880;
        /** 前端分片并发数（仅下发给前端） */
        private int concurrency = 3;
    }

    @Data
    public static class Cors {
        /** 允许的前端来源；为空表示允许任意来源（仅开发环境，生产必须显式配置） */
        private List<String> allowedOrigins = new ArrayList<>();
    }

    @Data
    public static class Security {
        /** 是否信任反向代理传入的 X-Forwarded-For / X-Real-IP（默认关闭，防止客户端伪造 IP 绕过限流） */
        private boolean trustForwardedHeaders = false;
        /** Redis 黑名单、计数和票据校验异常时是否拒绝请求（生产默认开启） */
        private boolean redisFailClosed = false;
    }

    @Data
    public static class Recycle {
        /** 回收站保留天数 */
        private int retentionDays = 30;
        /** 是否开启每日自动清理（生产默认关闭，人工确认后开启） */
        private boolean cleanupEnabled = true;
        /** 每日清理时间，默认 04:00 */
        private String cleanupCron = "0 0 4 * * *";
    }

    @Data
    public static class Share {
        /** 提取码校验通过后签发的访问票据有效期（分钟） */
        private int ticketTtlMinutes = 30;
        /** 提取码失败计数窗口（分钟） */
        private int verifyWindowMinutes = 1;
        /** 窗口内允许的提取码失败次数 */
        private int verifyFailLimit = 5;
        /** 超限后锁定时间（分钟） */
        private int lockMinutes = 10;
        /** 分享有效期上限（天），0 表示不限制 */
        private int maxExpireDays = 30;
        /** 公开访问页面地址前缀，用于生成 shareUrl */
        private String publicBaseUrl = "http://localhost/s/";
        /** 防盗链 Referer 白名单（主机名，可含子域）；为空表示不校验 Referer */
        private List<String> refererWhitelist = new ArrayList<>();
    }
}
