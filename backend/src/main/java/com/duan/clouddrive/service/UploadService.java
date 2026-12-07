package com.duan.clouddrive.service;

import com.duan.clouddrive.dto.UploadCheckRequest;
import com.duan.clouddrive.dto.UploadInitRequest;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.UploadCheckVO;
import com.duan.clouddrive.vo.UploadInitVO;
import com.duan.clouddrive.vo.UploadStatusVO;
import org.springframework.web.multipart.MultipartFile;

public interface UploadService {

    /** 秒传校验：命中时直接创建文件记录。 */
    UploadCheckVO check(UploadCheckRequest request);

    UploadInitVO init(UploadInitRequest request);

    UploadStatusVO status(String uploadId);

    UploadStatusVO uploadChunk(String uploadId, int chunkIndex, MultipartFile chunk, String chunkSha256);

    /** 合并分片；fileId 非空表示覆盖上传到已有文件（C4），为空表示新建文件。 */
    FileVO merge(String uploadId, Long fileId);

    /** 在线创建文本文件（md/txt/csv）：内容直接写入对象存储并生成初始版本。 */
    FileVO createFile(String name, Long folderId, String content);

    /** 兼容旧调用：不带目标文件，按新建文件处理。 */
    default FileVO merge(String uploadId) {
        return merge(uploadId, null);
    }
}
