package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.FileInfo;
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

    /** 忽略逻辑删除，取单条（回收站恢复用）。 */
    @Select("SELECT * FROM file_info WHERE id = #{id} AND user_id = #{userId}")
    FileInfo selectAnyById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT * FROM file_info WHERE user_id = #{userId} AND is_deleted = 1 ORDER BY deleted_time DESC")
    List<FileInfo> selectAllDeleted(@Param("userId") Long userId);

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
}