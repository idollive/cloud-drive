package com.duan.clouddrive.service;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.dto.RestoreRequest;
import com.duan.clouddrive.vo.RecycleItemVO;

public interface RecycleService {

    PageResult<RecycleItemVO> list(int page, int size);

    /** 恢复文件或文件夹。 */
    void restore(RestoreRequest request);

    /** 彻底删除，释放配额。 */
    void purge(RestoreRequest request);

    /** 清空回收站。 */
    void empty();
}
