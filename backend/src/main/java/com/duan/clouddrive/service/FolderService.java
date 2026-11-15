package com.duan.clouddrive.service;

import com.duan.clouddrive.dto.CreateFolderRequest;
import com.duan.clouddrive.vo.BreadcrumbVO;
import com.duan.clouddrive.vo.FolderVO;

import java.util.List;

public interface FolderService {

    /** 当前用户的完整目录树（根为虚拟节点，返回其子节点列表）。 */
    List<FolderVO> tree();

    /** 从根到指定文件夹的面包屑。 */
    List<BreadcrumbVO> breadcrumb(Long folderId);

    /** 新建文件夹。 */
    FolderVO create(CreateFolderRequest request);

    /** 重命名文件夹。 */
    FolderVO rename(Long id, String name);

    /** 移动文件夹。 */
    FolderVO move(Long id, Long targetParentId);

    /** 递归逻辑删除文件夹及其子树。 */
    void delete(Long id);
}
