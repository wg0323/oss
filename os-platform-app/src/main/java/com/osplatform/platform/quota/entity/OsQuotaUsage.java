package com.osplatform.platform.quota.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 配额用量，DB 为权威来源。
 *
 * @author os-platform
 */
@Data
@TableName("os_quota_usage")
public class OsQuotaUsage {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long appId;

    private Long usedBytes;

    private Long usedFiles;

    private Long reservedBytes;

    private Long reservedFiles;

    private LocalDateTime calibratedAt;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
