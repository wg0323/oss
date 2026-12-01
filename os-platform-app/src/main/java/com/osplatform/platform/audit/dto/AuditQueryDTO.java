package com.osplatform.platform.audit.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计查询条件（管理端）。
 *
 * @author os-platform
 */
@Data
public class AuditQueryDTO {

    private Long appId;

    private String fileId;

    private String action;

    private Integer result;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private int pageNo = 1;

    private int pageSize = 20;
}
