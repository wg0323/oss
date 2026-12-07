package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 单文件下载 URL。
 *
 * @author os-platform
 */
@Data
@Schema(description = "单文件下载 URL")
public class DownloadUrlVO {

    @Schema(description = "预签名 GET URL（有效期内可重复访问）",
            example = "http://127.0.0.1:9000/os-platform/1/01/f?id=...")
    private String url;

    @Schema(description = "过期时间", example = "2026-12-01T10:20:30+08:00")
    private LocalDateTime expiresAt;
}
