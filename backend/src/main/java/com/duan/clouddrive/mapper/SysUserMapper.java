package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.SysUser;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    /** 减少已用空间，不低于 0。 */
    @Update("UPDATE sys_user SET used_bytes = GREATEST(CAST(used_bytes AS SIGNED) - #{bytes}, 0), update_time = NOW() WHERE id = #{userId}")
    int decreaseUsedBytes(@Param("userId") Long userId, @Param("bytes") long bytes);

    /** 增加已用空间（不校验配额，仅供兼容旧调用）。 */
    @Update("UPDATE sys_user SET used_bytes = used_bytes + #{bytes}, update_time = NOW() WHERE id = #{userId}")
    int increaseUsedBytes(@Param("userId") Long userId, @Param("bytes") long bytes);

    /** 条件增加已用空间：仅当增量后不超过配额时生效，返回 0 表示配额不足。 */
    @Update("UPDATE sys_user SET used_bytes = used_bytes + #{bytes}, update_time = NOW() " +
            "WHERE id = #{userId} AND used_bytes + #{bytes} <= quota_bytes")
    int increaseUsedBytesWithinQuota(@Param("userId") Long userId, @Param("bytes") long bytes);
}