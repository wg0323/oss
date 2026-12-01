package com.osplatform.platform.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量签发分片预签名请求（≤50 片/批）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "批量签发分片预签名请求")
public class PartsPresignDTO {

    @NotEmpty(message = "partNumbers 不能为空")
    @Size(max = 50, message = "每批最多 50 个分片")
    @Schema(description = "分片号列表（1 起，去重，≤50 个）", example = "[1,2,3]",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private List<@NotNull(message = "分片号不能为空") @Positive(message = "分片号必须大于 0")
            @Max(value = 10000, message = "分片号不能超过 10000") Integer> partNumbers;
}
