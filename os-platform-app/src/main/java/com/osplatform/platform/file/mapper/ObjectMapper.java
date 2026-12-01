package com.osplatform.platform.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.file.entity.OsObject;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 物理对象 Mapper。
 *
 * @author os-platform
 */
@Mapper
public interface ObjectMapper extends BaseMapper<OsObject> {

    /**
     * 可物理回收的对象：ACTIVE 且 ref_count=0，且引用文件要么不存在、要么均为 DELETED（status=5）且删除满保留期。
     */
    @Select("SELECT o.id, o.bucket, o.object_key FROM os_object o "
            + "WHERE o.status = 1 AND o.ref_count = 0 "
            + "AND NOT EXISTS (SELECT 1 FROM os_file f WHERE f.object_key = o.object_key "
            + "AND (f.status <> 5 OR f.delete_time IS NULL OR f.delete_time > #{deletedBefore})) "
            + "ORDER BY o.id LIMIT #{batch}")
    List<OsObject> findReclaimable(@Param("deletedBefore") LocalDateTime deletedBefore, @Param("batch") int batch);

    /**
     * 引用计数异常：ref_count=0 但仍被 AVAILABLE（status=4）文件引用的对象。
     */
    @Select("SELECT o.id, o.bucket, o.object_key FROM os_object o "
            + "WHERE o.ref_count = 0 "
            + "AND EXISTS (SELECT 1 FROM os_file f WHERE f.object_key = o.object_key AND f.status = 4) "
            + "ORDER BY o.id LIMIT #{limit}")
    List<OsObject> findRefCountZeroReferenced(@Param("limit") int limit);
}
