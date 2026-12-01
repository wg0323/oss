package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 批量下载 URL 中的单条结果。
 *
 * @author os-platform
 */
@Data
@Schema(description = "批量下载 URL 单条结果")
public class DownloadUrlItemVO {

    @Schema(description = "文件ID", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "预签名 GET URL（有效期内可重复访问）",
            example = "http://127.0.0.1:9000/os-platform/1/01/f?id=...")
    private String url;

    @Schema(description = "过期时间", example = "2026-12-01T10:20:30+08:00")
    private LocalDateTime expiresAt;
}
