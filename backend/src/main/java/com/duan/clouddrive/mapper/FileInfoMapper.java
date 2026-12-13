package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.duan.clouddrive.entity.FileInfo;
import com.duan.clouddrive.vo.RecycleRowVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface FileInfoMapper extends BaseMapper<FileInfo> {

    /** 统计引用该对象键的记录数（含回收站中的记录）。 */
    @Select("SELECT COUNT(*) FROM file_info WHERE object_key = #{objectKey}")
    long countAnyByObjectKey(@Param("objectKey") String objectKey);

    /** GC 全量引用快照：回收站中的文件仍占用对象，必须纳入。 */
    @Select("SELECT DISTINCT object_key FROM file_info")
    List<String> selectAllObjectKeys();

    /** 忽略逻辑删除，取单条（回收站恢复用）。 */
    @Select("SELECT * FROM file_info WHERE id = #{id} AND user_id = #{userId}")
    FileInfo selectAnyById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT * FROM file_info WHERE user_id = #{userId} AND is_deleted = 1 ORDER BY deleted_time DESC")
    List<FileInfo> selectAllDeleted(@Param("userId") Long userId);

    @Select("SELECT * FROM file_info WHERE is_deleted = 1 AND deleted_time IS NOT NULL AND deleted_time < #{cutoff}")
    List<FileInfo> selectExpired(@Param("cutoff") java.time.LocalDateTime cutoff);

    @Select("SELECT COUNT(*) FROM file_info WHERE user_id = #{userId} AND is_deleted = 1")
    long countDeleted(@Param("userId") Long userId);

    @Select("SELECT * FROM file_info WHERE user_id = #{userId} AND is_deleted = 1 AND folder_id = #{folderId}")
    List<FileInfo> selectDeletedByFolder(@Param("userId") Long userId, @Param("folderId") Long folderId);

    /** 取目录下全部文件（含活跃与回收站），彻底删除文件夹时清理用。 */
    @Select("SELECT * FROM file_info WHERE user_id = #{userId} AND folder_id = #{folderId}")
    List<FileInfo> selectAnyByFolder(@Param("userId") Long userId, @Param("folderId") Long folderId);

    @Delete("DELETE FROM file_info WHERE id = #{id} AND user_id = #{userId}")
    int physicalDelete(@Param("id") Long id, @Param("userId") Long userId);

    @Update("UPDATE file_info SET is_deleted = 0, deleted_time = NULL, folder_id = #{folderId}, update_time = NOW() " +
            "WHERE id = #{id} AND user_id = #{userId}")
    int restore(@Param("id") Long id, @Param("userId") Long userId, @Param("folderId") Long folderId);

    @Update("UPDATE file_info SET is_deleted = 1, deleted_time = #{time}, update_time = NOW() " +
            "WHERE user_id = #{userId} AND folder_id = #{folderId} AND is_deleted = 0")
    int deleteByFolder(@Param("userId") Long userId, @Param("folderId") Long folderId,
                       @Param("time") java.time.LocalDateTime time);

    @Update("UPDATE file_info SET folder_id = #{folderId}, update_time = NOW() WHERE user_id = #{userId} AND folder_id = #{oldFolderId}")
    int moveFolderFiles(@Param("userId") Long userId, @Param("oldFolderId") Long oldFolderId, @Param("folderId") Long folderId);

    /**
     * 回收站分页查询（TD4）：UNION ALL 合并 file_info 与 folder 的已删除记录，统一列后按删除时间倒序。
     * 注意 1：自定义 SQL 不会被 MyBatis-Plus 逻辑删除插件改写，必须显式写 is_deleted = 1。
     * 注意 2：列别名与 RecycleRowVO 属性一一对应；size 仅文件有值，文件夹为 NULL。
     */
    @Select("SELECT 'file' AS type, id AS fileId, folder_id AS folderId, name AS name, size AS size, " +
            "deleted_time AS deletedTime FROM file_info " +
            "WHERE user_id = #{userId} AND is_deleted = 1 " +
            "UNION ALL " +
            "SELECT 'folder' AS type, id AS fileId, parent_id AS folderId, name AS name, NULL AS size, " +
            "deleted_time AS deletedTime FROM folder " +
            "WHERE user_id = #{userId} AND is_deleted = 1 " +
            "UNION ALL " +
            "SELECT 'share' AS type, s.id AS fileId, s.target_id AS folderId, " +
            "COALESCE(f.name, d.name, CONCAT('分享 ', s.share_code)) AS name, NULL AS size, " +
            "s.update_time AS deletedTime FROM share_link s " +
            "LEFT JOIN file_info f ON s.target_type = 1 AND f.id = s.target_id " +
            "LEFT JOIN folder d ON s.target_type = 2 AND d.id = s.target_id " +
            "WHERE s.user_id = #{userId} AND s.is_deleted = 1 " +
            "ORDER BY deletedTime DESC")
    IPage<RecycleRowVO> selectRecyclePage(IPage<RecycleRowVO> page, @Param("userId") Long userId);
}
