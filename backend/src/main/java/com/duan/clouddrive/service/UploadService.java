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

    FileVO merge(String uploadId);
}
