package com.osplatform.platform.app.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 编辑应用请求，AppKey 与密钥不可通过该接口修改。
 *
 * @author os-platform
 */
@Data
@Schema(description = "编辑应用请求")
public class AppUpdateDTO {

    @NotBlank(message = "应用名称不能为空")
    @Size(max = 64, message = "应用名称不能超过 64 个字符")
    @Schema(description = "应用名称", example = "外卖业务中台", requiredMode = Schema.RequiredMode.REQUIRED)
    private String appName;

    @NotNull(message = "容量配额不能为空")
    @Positive(message = "容量配额必须大于 0")
    @Schema(description = "容量配额（字节），不得低于已用与预占之和", example = "214748364800",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Long quotaBytes;

    @NotNull(message = "文件数配额不能为空")
    @Positive(message = "文件数配额必须大于 0")
    @Schema(description = "文件数配额，不得低于已用与预占之和", example = "500000",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Long quotaFiles;

    @NotNull(message = "单文件上限不能为空")
    @Positive(message = "单文件上限必须大于 0")
    @Schema(description = "单文件上限（字节，最大 5TiB）", example = "107374182400",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Long maxFileSize;

    @NotNull(message = "普通上传阈值不能为空")
    @Positive(message = "普通上传阈值必须大于 0")
    @Schema(description = "普通上传阈值（字节），不超过该值走普通上传", example = "8388608",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer multipartThreshold;

    @NotNull(message = "秒传开关不能为空")
    @Schema(description = "秒传开关", example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean instantUploadEnabled;

    @NotEmpty(message = "MIME 白名单不能为空")
    @Size(max = 100, message = "MIME 白名单不能超过 100 项")
    @Schema(description = "MIME 白名单，支持 image/* 通配", example = "[\"image/*\", \"application/pdf\"]",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private List<String> allowedTypes;

    @Size(max = 255, message = "备注不能超过 255 个字符")
    @Schema(description = "备注", example = "外卖订单小票与商品图")
    private String remark;
}
