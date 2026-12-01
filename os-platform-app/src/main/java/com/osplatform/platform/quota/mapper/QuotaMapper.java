package com.osplatform.platform.quota.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.osplatform.platform.quota.entity.OsQuotaUsage;
import com.osplatform.platform.quota.entity.QuotaLimitCheck;
import com.osplatform.platform.quota.vo.QuotaOverviewVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Result;
import org.apache.ibatis.annotations.Results;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 配额用量 Mapper：预占、转正、释放、直接占用与校准均为单条原子 SQL。
 *
 * @author os-platform
 */
@Mapper
public interface QuotaMapper extends BaseMapper<OsQuotaUsage> {

    /**
     * 预占：仅当已用 + 预占 + 本次 不超过应用配额时成功。
     */
    @Update("UPDATE os_quota_usage q JOIN os_app a ON a.id = q.app_id "
            + "SET q.reserved_bytes = q.reserved_bytes + #{bytes}, "
            + "q.reserved_files = q.reserved_files + #{files}, q.update_time = NOW(3) "
            + "WHERE q.app_id = #{appId} "
            + "AND q.used_bytes + q.reserved_bytes + #{bytes} <= a.quota_bytes "
            + "AND q.used_files + q.reserved_files + #{files} <= a.quota_files")
    int reserve(@Param("appId") Long appId, @Param("bytes") long bytes, @Param("files") long files);

    /**
     * 直接占用（秒传等无预占场景）：仅当不超限时成功。
     */
    @Update("UPDATE os_quota_usage q JOIN os_app a ON a.id = q.app_id "
            + "SET q.used_bytes = q.used_bytes + #{bytes}, q.used_files = q.used_files + #{files}, "
            + "q.update_time = NOW(3) "
            + "WHERE q.app_id = #{appId} "
            + "AND q.used_bytes + q.reserved_bytes + #{bytes} <= a.quota_bytes "
            + "AND q.used_files + q.reserved_files + #{files} <= a.quota_files")
    int occupyDirect(@Param("appId") Long appId, @Param("bytes") long bytes, @Param("files") long files);

    /**
     * 预占转正式占用。
     */
    @Update("UPDATE os_quota_usage SET used_bytes = used_bytes + #{bytes}, used_files = used_files + #{files}, "
            + "reserved_bytes = reserved_bytes - #{bytes}, reserved_files = reserved_files - #{files}, "
            + "update_time = NOW(3) "
            + "WHERE app_id = #{appId} AND reserved_bytes >= #{bytes} AND reserved_files >= #{files}")
    int convertReserved(@Param("appId") Long appId, @Param("bytes") long bytes, @Param("files") long files);

    /**
     * 释放预占。
     */
    @Update("UPDATE os_quota_usage SET reserved_bytes = reserved_bytes - #{bytes}, "
            + "reserved_files = reserved_files - #{files}, update_time = NOW(3) "
            + "WHERE app_id = #{appId} AND reserved_bytes >= #{bytes} AND reserved_files >= #{files}")
    int releaseReserved(@Param("appId") Long appId, @Param("bytes") long bytes, @Param("files") long files);

    /**
     * 释放正式占用（软删时调用）。
     */
    @Update("UPDATE os_quota_usage SET used_bytes = used_bytes - #{bytes}, "
            + "used_files = used_files - #{files}, update_time = NOW(3) "
            + "WHERE app_id = #{appId} AND used_bytes >= #{bytes} AND used_files >= #{files}")
    int releaseUsed(@Param("appId") Long appId, @Param("bytes") long bytes, @Param("files") long files);

    /**
     * 失败路径判定：本次请求是否分别超出容量/文件数配额。
     */
    @Select("SELECT CASE WHEN q.used_bytes + q.reserved_bytes + #{bytes} > a.quota_bytes "
            + "THEN 1 ELSE 0 END AS bytes_exceeded, "
            + "CASE WHEN q.used_files + q.reserved_files + #{files} > a.quota_files "
            + "THEN 1 ELSE 0 END AS files_exceeded "
            + "FROM os_quota_usage q JOIN os_app a ON a.id = q.app_id WHERE q.app_id = #{appId}")
    QuotaLimitCheck checkLimits(@Param("appId") Long appId,
                                @Param("bytes") long bytes, @Param("files") long files);

    /**
     * 校准：按 AVAILABLE（status=4）重算正式占用，按 PENDING/UPLOADING（status IN (1,2)）重算预占。
     */
    @Update("UPDATE os_quota_usage q SET "
            + "q.used_bytes = (SELECT COALESCE(SUM(f.size), 0) FROM os_file f "
            + "WHERE f.app_id = q.app_id AND f.status = 4), "
            + "q.used_files = (SELECT COUNT(*) FROM os_file f "
            + "WHERE f.app_id = q.app_id AND f.status = 4), "
            + "q.reserved_bytes = (SELECT COALESCE(SUM(f.size), 0) FROM os_file f "
            + "WHERE f.app_id = q.app_id AND f.status IN (1, 2)), "
            + "q.reserved_files = (SELECT COUNT(*) FROM os_file f "
            + "WHERE f.app_id = q.app_id AND f.status IN (1, 2)), "
            + "q.calibrated_at = NOW(3), q.update_time = NOW(3) "
            + "WHERE q.app_id = #{appId}")
    int recalibrate(@Param("appId") Long appId);

    /**
     * 配额看板：全部应用与用量（无配额行的应用用量为空）。
     */
    @Results(id = "quotaOverviewMap", value = {
            @Result(column = "app_id", property = "appId"),
            @Result(column = "app_name", property = "appName"),
            @Result(column = "quota_bytes", property = "quotaBytes"),
            @Result(column = "quota_files", property = "quotaFiles"),
            @Result(column = "used_bytes", property = "usedBytes"),
            @Result(column = "reserved_bytes", property = "reservedBytes"),
            @Result(column = "used_files", property = "usedFiles"),
            @Result(column = "reserved_files", property = "reservedFiles"),
            @Result(column = "calibrated_at", property = "calibratedAt")
    })
    @Select("SELECT a.id AS app_id, a.app_name, a.quota_bytes, a.quota_files, "
            + "q.used_bytes, q.reserved_bytes, q.used_files, q.reserved_files, q.calibrated_at "
            + "FROM os_app a LEFT JOIN os_quota_usage q ON q.app_id = a.id ORDER BY a.id")
    List<QuotaOverviewVO> selectOverview();
}
