package com.duan.clouddrive.service;

import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.FileVersionVO;

import java.util.List;

/**
 * 文件历史版本服务（C4）。
 */
public interface FileVersionService {

    /** 版本列表（按版本号倒序），首次访问时懒初始化当前内容快照。 */
    List<FileVersionVO> list(Long fileId);

    /** 回滚到指定版本：内容写回文件并生成一个新版本。 */
    FileVO rollback(Long fileId, Integer versionNo);

    /** 保存在线编辑内容为文件新版本（Markdown），baseVersion 用于乐观并发校验。 */
    FileVO saveContent(Long fileId, byte[] content, Integer baseVersion, String remark);

    /** 生成指定版本的下载签名 URL。 */
    String downloadUrl(Long fileId, Integer versionNo);

    /** 删除一条历史版本记录（当前版本不可删除）。 */
    void delete(Long fileId, Integer versionNo);
}
