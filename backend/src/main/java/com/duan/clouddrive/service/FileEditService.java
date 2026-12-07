package com.duan.clouddrive.service;

import com.duan.clouddrive.vo.EditSessionVO;

/** 在线编辑会话：编辑锁 + 草稿（断线恢复）。 */
public interface FileEditService {

    /** 打开/占用编辑锁，返回锁令牌、基准版本与可恢复草稿。 */
    EditSessionVO open(Long fileId);

    /** 续租编辑锁。 */
    void renew(Long fileId, String lockToken);

    /** 释放编辑锁。 */
    void close(Long fileId, String lockToken);

    /** 保存编辑草稿（不生成正式版本），返回保存时间。 */
    String saveDraft(Long fileId, String lockToken, Integer baseVersion, String content);

    /** 删除草稿（用户选择忽略草稿或保存正式版本后）。 */
    void deleteDraft(Long fileId);

    /** 清理草稿（内部调用，不做所有者校验，用于保存正式版本后清理）。 */
    void clearDraft(Long fileId);
}
