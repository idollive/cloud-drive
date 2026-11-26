package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.UploadChunk;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface UploadChunkMapper extends BaseMapper<UploadChunk> {

    @Select("SELECT * FROM upload_chunk WHERE upload_id = #{uploadId} AND status = 1 ORDER BY chunk_index")
    List<UploadChunk> selectByUploadId(String uploadId);

    @Select("SELECT DISTINCT temp_object_key FROM upload_chunk WHERE status = 1")
    List<String> selectActiveObjectKeys();

    @Select("SELECT COUNT(*) FROM upload_chunk WHERE status = 1 AND temp_object_key = #{objectKey}")
    long countActiveByObjectKey(String objectKey);
}
