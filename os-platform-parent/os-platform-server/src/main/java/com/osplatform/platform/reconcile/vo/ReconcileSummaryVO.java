package com.osplatform.platform.reconcile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;

/**
 * 对账汇总（按日期）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "对账汇总")
public class ReconcileSummaryVO {

    @Schema(description = "对账日期", example = "2026-12-01")
    private LocalDate taskDate;

    @Schema(description = "孤儿对象数", example = "2")
    private Integer orphanObject;

    @Schema(description = "幽灵记录数", example = "0")
    private Integer ghostFile;

    @Schema(description = "内容不一致数", example = "1")
    private Integer contentMismatch;

    @Schema(description = "无主会话数", example = "3")
    private Integer orphanSession;

    @Schema(description = "COMPLETING 卡死数", example = "0")
    private Integer stuckCompleting;

    @Schema(description = "引用计数异常数", example = "0")
    private Integer refCountAbnormal;

    @Schema(description = "待处理数", example = "5")
    private Integer pending;

    @Schema(description = "已忽略数", example = "1")
    private Integer ignored;

    @Schema(description = "已处置数", example = "3")
    private Integer handled;
}
