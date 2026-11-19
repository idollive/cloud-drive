package com.duan.clouddrive.service;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.vo.FileVO;

public interface FileService {

    /** 分页列出某目录下的文件。 */
    PageResult<FileVO> list(Long folderId, String keyword, int page, int size, String sort, String order);

    FileVO detail(Long id);

    FileVO rename(Long id, String name);

    FileVO move(Long id, Long folderId);

    /** 复制文件到目标文件夹，共享同一对象实体（内容寻址）。 */
    FileVO copy(Long id, Long folderId);

    /** 逻辑删除文件，进入回收站。 */
    void delete(Long id);

    /** 生成 5 分钟有效的下载签名 URL。 */
    String downloadUrl(Long id);
}