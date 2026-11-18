package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.FileTag;
import lombok.Data;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/** FileTag Mapper。 */
@Mapper
public interface FileTagMapper extends BaseMapper<FileTag> {

    /**
     * 批量统计标签下「未删除」文件数量（C5 标签列表 fileCount）。
     * 关联 file_info 过滤 is_deleted=0 与属主，保证与检索结果一致。
     */
    @Select("<script>" +
            "SELECT r.tag_id AS tagId, COUNT(*) AS fileCount " +
            "FROM file_tag_rel r JOIN file_info f ON f.id = r.file_id " +
            "WHERE f.is_deleted = 0 AND f.user_id = #{userId} " +
            "AND r.tag_id IN " +
            "<foreach collection='tagIds' item='tagId' open='(' separator=',' close=')'>#{tagId}</foreach> " +
            "GROUP BY r.tag_id" +
            "</script>")
    List<TagFileCount> countFilesByTagIds(@Param("userId") Long userId, @Param("tagIds") Collection<Long> tagIds);

    /** 标签文件数统计行（仅供内部使用）。 */
    @Data
    class TagFileCount {
        private Long tagId;
        private Long fileCount;
    }
}
