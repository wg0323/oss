package com.osplatform.platform.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作审计。
 *
 * @author os-platform
 */
@Data
@TableName("os_audit_log")
public class OsAuditLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long appId;

    private String fileId;

    /**
     * 动作码，取值见表注释（PRESIGN_UPLOAD/CONFIRM/...）。
     */
    private String action;

    private String sourceIp;

    /**
     * 1-成功，0-失败。
     */
    private Integer result;

    private Integer errorCode;

    private Integer costMs;

    private String operator;

    private String bizTraceId;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
