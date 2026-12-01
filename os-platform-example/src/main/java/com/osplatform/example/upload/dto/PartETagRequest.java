package com.osplatform.example.upload.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 单个分片 ETag。
 *
 * @author os-platform
 */
@Data
public class PartETagRequest {

    @NotNull(message = "partNumber 不能为空")
    @Positive(message = "partNumber 必须大于 0")
    private Integer partNumber;

    @NotBlank(message = "etag 不能为空")
    @Size(max = 100, message = "etag 不能超过 100 个字符")
    private String etag;
}
