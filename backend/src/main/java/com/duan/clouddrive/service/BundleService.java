package com.duan.clouddrive.service;

import java.io.OutputStream;
import java.util.List;

/** H1/H2：当前用户维度的打包下载（所有者校验在服务内完成）。 */
public interface BundleService {

    /** 文件夹打包名（含 .zip），同时校验归属。 */
    String folderZipName(Long folderId);

    /** 递归打包文件夹子树。 */
    void writeFolderZip(Long folderId, OutputStream outputStream);

    /** 批量打包所选文件。 */
    void writeFilesZip(List<Long> fileIds, OutputStream outputStream);
}