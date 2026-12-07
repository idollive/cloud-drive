package com.duan.clouddrive.service;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.vo.FilePreviewVO;
import com.duan.clouddrive.vo.FileVO;

import java.util.List;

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

    /** H3：生成 inline 预览签名 URL 与可预览标记。 */
    FilePreviewVO previewUrl(Long id);

    /** 同源流式输出文件原始内容，供前端渲染 Markdown / Word 等在线预览。 */
    void writePreviewContent(Long id, jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException;

    /** H2：批量删除（入回收站），返回处理条数。 */
    int batchDelete(List<Long> fileIds);

    /** H2：批量移动到目标文件夹，返回处理条数。 */
    int batchMove(List<Long> fileIds, Long folderId);
}