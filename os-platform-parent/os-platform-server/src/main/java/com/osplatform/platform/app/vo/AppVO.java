package com.osplatform.platform.app.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 应用信息，不含密钥。
 *
 * @author os-platform
 */
@Data
@Schema(description = "应用信息")
public class AppVO {

    @Schema(description = "应用ID（字符串输出）", type = "string", example = "1750000000000000001")
    private Long id;

    @Schema(description = "应用名称", example = "外卖业务中台")
    private String appName;

    @Schema(description = "AppKey", example = "ak_2f8c19d4e7b04a6c9d1e5f7a")
    private String appKey;

    @Schema(description = "状态：1-启用，0-禁用", example = "1")
    private Integer status;

    @Schema(description = "容量配额（字节）", example = "214748364800")
    private Long quotaBytes;

    @Schema(description = "文件数配额", example = "500000")
    private Long quotaFiles;

    @Schema(description = "单文件上限（字节）", example = "107374182400")
    private Long maxFileSize;

    @Schema(description = "普通上传阈值（字节）", example = "8388608")
    private Integer multipartThreshold;

    @Schema(description = "秒传开关", example = "true")
    private Boolean instantUploadEnabled;

    @Schema(description = "MIME 白名单", example = "[\"image/*\", \"application/pdf\"]")
    private List<String> allowedTypes;

    @Schema(description = "备注", example = "外卖订单小票与商品图")
    private String remark;

    @Schema(description = "创建时间", example = "2026-11-20T10:24:31+08:00")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", example = "2026-11-20T10:24:31+08:00")
    private LocalDateTime updateTime;
}
