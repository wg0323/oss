package com.osplatform.platform.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 客户端上报的单个分片 ETag。
 *
 * @author os-platform
 */
@Data
@Schema(description = "客户端上报的分片 ETag")
public class PartETagDTO {

    @NotNull(message = "partNumber 不能为空")
    @Positive(message = "partNumber 必须大于 0")
    @Schema(description = "分片号（1 起）", example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
    private Integer partNumber;

    @NotBlank(message = "etag 不能为空")
    @Size(max = 100, message = "etag 不能超过 100 个字符")
    @Schema(description = "PUT 响应头 ETag（带不带引号均可）", example = "\"915b9f343910f0dd4bf25f7a97782439\"",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String etag;
}
