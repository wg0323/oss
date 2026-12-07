package com.osplatform.platform.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 放弃分片上传请求。
 *
 * @author os-platform
 */
@Data
@Schema(description = "放弃分片上传请求")
public class AbortDTO {

    @Size(max = 64, message = "原因不能超过 64 个字符")
    @Schema(description = "放弃原因（仅记录日志）", example = "客户端取消上传")
    private String reason;
}
