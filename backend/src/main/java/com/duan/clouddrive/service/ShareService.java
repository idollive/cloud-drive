package com.duan.clouddrive.service;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.dto.CreateShareRequest;
import com.duan.clouddrive.vo.ShareDetailVO;
import com.duan.clouddrive.vo.ShareItemVO;
import com.duan.clouddrive.vo.SharePublicVO;
import com.duan.clouddrive.vo.ShareVO;
import com.duan.clouddrive.vo.VerifyResultVO;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 分享服务：C1 分享管理、C2 公开访问（提取码/票据/统计）、C3 游客上传。
 */
public interface ShareService {

    /** 创建分享（文件或文件夹）。 */
    ShareVO create(CreateShareRequest request);

    /** 我的分享（分页，创建时间倒序）。 */
    PageResult<ShareVO> list(int page, int size);

    /** 分享详情（含最近 20 条访问日志）。 */
    ShareDetailVO detail(Long id);

    /** 取消分享（status=0）。 */
    void cancel(Long id);

    /** 删除已过期/已取消的分享（移入回收站，is_deleted=1）。 */
    void delete(Long id);

    /** 公开分享元数据；有提取码时，验票前仅返回最小信息。 */
    SharePublicVO publicMeta(String code, String accessToken);

    /** 文件夹分享的下一层条目（仅文件夹分享）。 */
    List<ShareItemVO> items(String code, String accessToken);

    /** 校验提取码并签发访问票据。 */
    VerifyResultVO verify(String code, String extractCode);

    /** 在线预览签名 URL。 */
    String previewUrl(String code, String accessToken, Long fileId);

    /** 下载签名 URL（受权限与下载次数限制）。 */
    String downloadUrl(String code, String accessToken, Long fileId);

    /** H1：文件夹分享整体打包下载（ZIP 流式）。 */
    void folderZip(String code, String accessToken, java.io.OutputStream outputStream);

    /** 游客上传到文件夹分享（仅 UPLOAD 权限）。 */
    ShareItemVO guestUpload(String code, String accessToken, MultipartFile file);
}
