package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 普通上传预签名结果；秒传命中或 bizKey 已可用时 uploadUrl 为空。
 *
 * @author os-platform
 */
@Data
@Schema(description = "普通上传预签名结果")
public class PresignUploadVO {

    @Schema(description = "文件ID（UUIDv7）", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "是否秒传命中（true 时无需上传）", example = "false")
    private Boolean instant;

    @Schema(description = "PUT 预签名 URL，为空表示无需上传", example = "http://127.0.0.1:9000/os-platform/1/01/xxx?X-Amz-Signature=...")
    private String uploadUrl;

    @Schema(description = "PUT 时必须回传的请求头（如 Content-Type）")
    private Map<String, String> headers;

    @Schema(description = "URL 过期时间", example = "2026-12-01T10:25:30+08:00")
    private LocalDateTime expiresAt;
}
