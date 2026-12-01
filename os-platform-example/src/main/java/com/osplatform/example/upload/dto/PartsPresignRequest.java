package com.osplatform.example.upload.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量签发分片 URL 请求，单批最多 50 片。
 *
 * @author os-platform
 */
@Data
public class PartsPresignRequest {

    @NotEmpty(message = "partNumbers 不能为空")
    @Size(max = 50, message = "每批最多 50 个分片")
    private List<@NotNull(message = "分片号不能为空") @Positive(message = "分片号必须大于 0")
            @Max(value = 10000, message = "分片号不能超过 10000") Integer> partNumbers;
}
