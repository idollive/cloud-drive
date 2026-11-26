package com.duan.clouddrive.service;

/** 内容寻址对象的引用回收与孤儿补偿。 */
public interface StorageGcService {

    /** 每日调度入口；是否执行由 app.storage.gc-enabled 决定。 */
    void scheduledCleanup();

    /** 立即执行一次孤儿补偿，返回删除对象数（供测试与运维手工触发）。 */
    int cleanupOrphans();

    /** 文件/版本元数据删除后，仅在全部引用归零时回收对象；事务提交后才访问 S3。 */
    void deleteIfUnreferenced(String objectKey);
}
