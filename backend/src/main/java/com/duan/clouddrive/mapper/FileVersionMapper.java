package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.FileVersion;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/** FileVersion Mapper。 */
@Mapper
public interface FileVersionMapper extends BaseMapper<FileVersion> {

    @Select("SELECT DISTINCT object_key FROM file_version")
    List<String> selectAllObjectKeys();

    @Select("SELECT COUNT(*) FROM file_version WHERE object_key = #{objectKey}")
    long countByObjectKey(@Param("objectKey") String objectKey);

    @Delete("DELETE FROM file_version WHERE file_id = #{fileId}")
    int deleteByFileId(@Param("fileId") Long fileId);
}