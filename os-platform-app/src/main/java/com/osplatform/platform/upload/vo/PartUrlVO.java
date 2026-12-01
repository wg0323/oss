package com.osplatform.platform.upload.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 单个分片的预签名 PUT URL。
 *
 * @author os-platform
 */
@Data
@Schema(description = "分片预签名 URL")
public class PartUrlVO {

    @Schema(description = "分片号（1 起）", example = "1")
    private Integer partNumber;

    @Schema(description = "预签名 PUT URL", example = "http://127.0.0.1:9000/os-platform/1/01/xxx?partNumber=1&uploadId=...")
    private String url;

    @Schema(description = "URL 过期时间", example = "2026-12-01T11:15:30+08:00")
    private LocalDateTime expiresAt;
}
