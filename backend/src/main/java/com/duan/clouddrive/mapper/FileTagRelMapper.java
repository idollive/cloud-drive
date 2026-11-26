package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.FileTagRel;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** FileTagRel Mapper。 */
@Mapper
public interface FileTagRelMapper extends BaseMapper<FileTagRel> {

    @Delete("DELETE FROM file_tag_rel WHERE file_id = #{fileId}")
    int deleteByFileId(@Param("fileId") Long fileId);
}