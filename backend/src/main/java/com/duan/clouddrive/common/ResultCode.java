package com.duan.clouddrive.common;

import lombok.Getter;

/**
 * 统一错误码。分段规则见 CONVENTIONS.md §3.3。
 */
@Getter
public enum ResultCode {

    SUCCESS(0, "success"),

    // 通用 1xxxx
    PARAM_ERROR(10001, "参数校验失败"),
    RESOURCE_NOT_FOUND(10002, "请求的资源不存在"),
    METHOD_NOT_ALLOWED(10003, "请求方法不支持"),

    // 用户与认证 2xxxx
    PASSWORD_ERROR(20001, "用户名或密码错误"),
    UNAUTHORIZED(20002, "登录状态已失效，请重新登录"),
    FORBIDDEN(20003, "无权限执行该操作"),
    USER_NOT_FOUND(20004, "用户不存在"),
    USERNAME_EXISTS(20005, "用户名已存在"),
    USER_DISABLED(20006, "账号已被禁用"),
    OLD_PASSWORD_ERROR(20007, "原密码不正确"),
    LOGIN_LOCKED(20008, "登录失败次数过多，请稍后再试"),
    ADMIN_SELF_OPERATION_FORBIDDEN(20009, "不能对当前登录账号执行该操作"),
    REGISTER_DISABLED(20010, "注册功能已关闭"),

    // 文件与文件夹 3xxxx
    FILE_NOT_FOUND(30001, "文件不存在"),
    QUOTA_EXCEEDED(30002, "存储空间不足"),
    FILE_TOO_LARGE(30003, "文件超出大小限制"),
    FOLDER_NOT_FOUND(30004, "文件夹不存在"),
    FOLDER_NAME_EXISTS(30005, "同目录下已存在同名文件夹"),
    FILE_NAME_EXISTS(30006, "同目录下已存在同名文件"),
    FOLDER_MOVE_INVALID(30007, "不能移动到自身或子目录"),
    UPLOAD_SESSION_NOT_FOUND(30008, "上传会话不存在或已过期"),
    UPLOAD_CHUNK_INCOMPLETE(30009, "分片不完整，请续传后合并"),
    UPLOAD_HASH_MISMATCH(30010, "文件校验失败，请重新上传"),

    // 版本与标签（同属文件域 3xxxx）
    VERSION_NOT_FOUND(30011, "文件版本不存在"),
    VERSION_NOT_DELETABLE(30012, "当前版本不能删除"),
    TAG_NOT_FOUND(30013, "标签不存在"),
    TAG_NAME_EXISTS(30014, "标签名称已存在"),
    TAG_LIMIT_EXCEEDED(30015, "标签数量已达上限（50 个）"),
    FILE_TAG_LIMIT_EXCEEDED(30016, "单个文件最多绑定 10 个标签"),
    VERSION_CONFLICT(30017, "文件已被其他会话更新，请刷新后重试"),
    LOCK_CONFLICT(30018, "文件正在被其他用户编辑，请稍后重试"),
    LOCK_LOST(30019, "编辑锁已失效，请重新打开编辑器"),

    // 分享 4xxxx
    SHARE_NOT_FOUND(40001, "分享不存在或已被取消"),
    EXTRACT_CODE_ERROR(40002, "提取码错误"),
    SHARE_EXPIRED(40003, "分享已过期"),
    DOWNLOAD_LIMIT_EXCEEDED(40004, "分享下载次数已达上限"),
    SHARE_PERMISSION_DENIED(40005, "当前分享不允许该操作"),
    EXTRACT_CODE_LOCKED(40006, "提取码尝试次数过多，请 10 分钟后再试"),
    RATE_LIMITED(40007, "操作过于频繁，请稍后再试"),

    // 系统 5xxxx
    SYSTEM_ERROR(50000, "系统繁忙，请稍后重试"),
    STORAGE_ERROR(50001, "存储服务不可用，请稍后重试");

    private final int code;
    private final String message;

    ResultCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
