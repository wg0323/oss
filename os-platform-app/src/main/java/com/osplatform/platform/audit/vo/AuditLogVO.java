package com.osplatform.platform.audit.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计日志（管理端只读展示）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "审计日志")
public class AuditLogVO {

    @Schema(description = "审计ID", type = "string", example = "1000000000000000001")
    private Long id;

    @Schema(description = "应用ID", type = "string", example = "1000000000000000002")
    private Long appId;

    @Schema(description = "文件ID", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "动作码", example = "DOWNLOAD_URL")
    private String action;

    @Schema(description = "来源IP", example = "10.0.0.8")
    private String sourceIp;

    @Schema(description = "结果：1-成功，0-失败", example = "1")
    private Integer result;

    @Schema(description = "失败时的业务错误码", example = "40401")
    private Integer errorCode;

    @Schema(description = "耗时（毫秒）", example = "12")
    private Integer costMs;

    @Schema(description = "业务透传操作人")
    private String operator;

    @Schema(description = "业务透传跟踪ID")
    private String bizTraceId;

    @Schema(description = "记录时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime createTime;
}
