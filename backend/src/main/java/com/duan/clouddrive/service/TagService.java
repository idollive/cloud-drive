package com.duan.clouddrive.service;

import com.duan.clouddrive.common.PageResult;
import com.duan.clouddrive.dto.CreateTagRequest;
import com.duan.clouddrive.dto.SetFileTagsRequest;
import com.duan.clouddrive.dto.UpdateTagRequest;
import com.duan.clouddrive.vo.FileVO;
import com.duan.clouddrive.vo.TagVO;

import java.util.List;

/** 标签与多条件检索服务（C5）。 */
public interface TagService {

    /** 当前用户标签列表（create_time 升序，含关联文件数）。 */
    List<TagVO> list();

    /** 新建标签：单用户最多 50 个，同名 30014。 */
    TagVO create(CreateTagRequest request);

    /** 编辑标签名称/颜色：不存在或非本人 30013，重名 30014。 */
    TagVO update(Long id, UpdateTagRequest request);

    /** 删除标签并解除全部文件关联。 */
    void delete(Long id);

    /** 覆盖式设置文件标签：文件非本人 30001，去重后超 10 个 30016，标签非本人 30013。 */
    List<TagVO> setFileTags(Long fileId, SetFileTagsRequest request);

    /** 多条件检索当前用户的文件，clamp 分页，结果填充标签。 */
    PageResult<FileVO> search(String keyword, String type, String category, String startTime, String endTime,
                              Long sizeMin, Long sizeMax, Long tagId, int page, int size);
}
