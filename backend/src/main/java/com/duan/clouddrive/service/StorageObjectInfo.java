package com.duan.clouddrive.service;

import java.time.Instant;

/** 对象存储列表项（仅 GC 所需的键与最后修改时间）。 */
public record StorageObjectInfo(String key, Instant lastModified) {
}
