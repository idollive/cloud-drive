package com.duan.clouddrive.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 认证代次（sys_user.token_version）读写，用于改密/禁用后立即使旧 Token 失效（TD1）。
 */
@Mapper
public interface TokenVersionMapper {

    @Select("SELECT token_version FROM sys_user WHERE id = #{userId} AND is_deleted = 0")
    Integer selectVersion(@Param("userId") Long userId);

    @Update("UPDATE sys_user SET token_version = token_version + 1 WHERE id = #{userId} AND is_deleted = 0")
    int bump(@Param("userId") Long userId);
}
