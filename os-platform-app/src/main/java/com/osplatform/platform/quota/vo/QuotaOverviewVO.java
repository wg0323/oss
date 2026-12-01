package com.osplatform.platform.quota.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 配额看板行（应用 + 实际用量）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "配额看板行")
public class QuotaOverviewVO {

    @Schema(description = "应用ID", type = "string", example = "1000000000000000001")
    private Long appId;

    @Schema(description = "应用名称", example = "订单中心")
    private String appName;

    @Schema(description = "容量配额（字节）", example = "10737418240")
    private Long quotaBytes;

    @Schema(description = "正式占用容量（字节）", example = "5368709120")
    private Long usedBytes;

    @Schema(description = "预占容量（字节）", example = "1048576")
    private Long reservedBytes;

    @Schema(description = "文件数配额", example = "100000")
    private Long quotaFiles;

    @Schema(description = "正式占用文件数", example = "1200")
    private Long usedFiles;

    @Schema(description = "预占文件数", example = "3")
    private Long reservedFiles;

    @Schema(description = "最近校准时间", example = "2026-12-01T05:00:00+08:00")
    private LocalDateTime calibratedAt;
}
