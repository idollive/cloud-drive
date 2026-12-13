package com.duan.clouddrive.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.duan.clouddrive.entity.ShareLink;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/** ShareLink Mapper。 */
@Mapper
public interface ShareLinkMapper extends BaseMapper<ShareLink> {

    /** 按分享码查询（含已取消/过期，供业务判断状态） */
    @Select("SELECT * FROM share_link WHERE share_code = #{code} AND is_deleted = 0 LIMIT 1")
    ShareLink selectByCode(@Param("code") String code);

    /** 访问次数 +1 */
    @Update("UPDATE share_link SET visit_count = visit_count + 1, update_time = NOW() WHERE id = #{id}")
    int increaseVisitCount(@Param("id") Long id);

    /** 下载次数 +1，受 max_downloads 限制（0 表示不限） */
    @Update("UPDATE share_link SET download_count = download_count + 1, update_time = NOW() "
            + "WHERE id = #{id} AND (max_downloads = 0 OR download_count < max_downloads)")
    int increaseDownloadCountWithinLimit(@Param("id") Long id);

    /** 忽略逻辑删除，取单条（回收站恢复/彻底删除用）。 */
    @Select("SELECT * FROM share_link WHERE id = #{id} AND user_id = #{userId}")
    ShareLink selectAnyById(@Param("id") Long id, @Param("userId") Long userId);

    /** 回收站中的分享（is_deleted=1）。 */
    @Select("SELECT * FROM share_link WHERE user_id = #{userId} AND is_deleted = 1")
    List<ShareLink> selectAllDeleted(@Param("userId") Long userId);

    /** 软删除到回收站；update_time 由 ON UPDATE 自动刷新为删除时间。 */
    @Update("UPDATE share_link SET is_deleted = 1, update_time = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND is_deleted = 0")
    int softDelete(@Param("id") Long id, @Param("userId") Long userId);

    /** 从回收站恢复。 */
    @Update("UPDATE share_link SET is_deleted = 0, update_time = NOW() "
            + "WHERE id = #{id} AND user_id = #{userId} AND is_deleted = 1")
    int restore(@Param("id") Long id, @Param("userId") Long userId);

    /** 彻底删除分享记录。 */
    @Delete("DELETE FROM share_link WHERE id = #{id} AND user_id = #{userId}")
    int physicalDelete(@Param("id") Long id, @Param("userId") Long userId);
}
