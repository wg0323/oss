package com.osplatform.platform.app.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * OpenAPI 应用约束，供 SDK 选择上传通道并缓存。
 *
 * @author os-platform
 */
@Data
@Schema(description = "应用约束")
public class AppConfigVO {

    @Schema(description = "普通上传阈值（字节），超过须分片上传", example = "8388608")
    private Integer multipartThreshold;

    @Schema(description = "单文件上限（字节）", example = "107374182400")
    private Long maxFileSize;

    @Schema(description = "秒传开关", example = "true")
    private Boolean instantUploadEnabled;

    @Schema(description = "MIME 白名单", example = "[\"image/*\", \"application/pdf\"]")
    private List<String> allowedTypes;
}
