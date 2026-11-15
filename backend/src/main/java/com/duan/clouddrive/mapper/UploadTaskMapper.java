package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.UploadTask;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface UploadTaskMapper extends BaseMapper<UploadTask> {

    @Select("SELECT * FROM upload_task WHERE upload_id = #{uploadId}")
    UploadTask selectByUploadId(String uploadId);

    @Update("UPDATE upload_task SET uploaded_chunks = "
            + "(SELECT COUNT(*) FROM upload_chunk WHERE upload_id = #{uploadId} AND status = 1) "
            + "WHERE upload_id = #{uploadId}")
    int refreshUploadedChunks(String uploadId);
}
