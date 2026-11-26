package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.Folder;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface FolderMapper extends BaseMapper<Folder> {

    /** 忽略逻辑删除，取单条（回收站恢复用）。 */
    @Select("SELECT * FROM folder WHERE id = #{id} AND user_id = #{userId}")
    Folder selectAnyById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT * FROM folder WHERE user_id = #{userId} AND is_deleted = 1 ORDER BY deleted_time DESC")
    List<Folder> selectAllDeleted(@Param("userId") Long userId);

    @Select("SELECT * FROM folder WHERE is_deleted = 1 AND deleted_time IS NOT NULL AND deleted_time < #{cutoff} ORDER BY depth ASC")
    List<Folder> selectExpired(@Param("cutoff") java.time.LocalDateTime cutoff);

    @Select("SELECT COUNT(*) FROM folder WHERE user_id = #{userId} AND is_deleted = 1")
    long countDeleted(@Param("userId") Long userId);

    /** 取子树（包含已删除），用于恢复时重算 path。 */
    @Select("SELECT * FROM folder WHERE user_id = #{userId} AND path LIKE CONCAT(#{path}, '%')")
    List<Folder> selectAnyByPathPrefix(@Param("userId") Long userId, @Param("path") String path);

    @Update("UPDATE folder SET is_deleted = 0, deleted_time = NULL, update_time = NOW(), " +
            "parent_id = #{parentId}, path = #{path}, depth = #{depth} WHERE id = #{id} AND user_id = #{userId}")
    int restore(@Param("id") Long id, @Param("userId") Long userId, @Param("parentId") Long parentId,
                @Param("path") String path, @Param("depth") Integer depth);

    @Delete("DELETE FROM folder WHERE id = #{id} AND user_id = #{userId}")
    int physicalDelete(@Param("id") Long id, @Param("userId") Long userId);
}
