package com.osplatform.platform.reconcile.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 对账条目（管理端）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "对账条目")
public class ReconcileItemVO {

    @Schema(description = "条目ID", type = "string", example = "1000000000000000001")
    private Long id;

    @Schema(description = "对账日期", example = "2026-12-01")
    private LocalDate taskDate;

    @Schema(description = "类型：1-孤儿对象，2-幽灵记录，3-内容不一致，4-无主会话，5-COMPLETING卡死，6-引用计数异常",
            example = "1")
    private Integer itemType;

    @Schema(description = "类型文案", example = "孤儿对象")
    private String itemTypeText;

    @Schema(description = "去重键（对象类为 objectKey，记录类为 fileId，无主会话为 uploadId）")
    private String itemKey;

    @Schema(description = "应用ID", type = "string")
    private Long appId;

    @Schema(description = "文件ID")
    private String fileId;

    @Schema(description = "对象键")
    private String objectKey;

    @Schema(description = "明细 JSON 原文", example = "{\"size\":1024}")
    private String detail;

    @Schema(description = "状态：1-待处理，2-已忽略，3-已处置", example = "1")
    private Integer status;

    @Schema(description = "状态文案", example = "待处理")
    private String statusText;

    @Schema(description = "处置人ID", type = "string")
    private Long handleUserId;

    @Schema(description = "处置时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime handleTime;

    @Schema(description = "创建时间", example = "2026-12-01T04:00:00+08:00")
    private LocalDateTime createTime;
}
