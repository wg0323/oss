package com.osplatform.platform.file.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 普通上传预签名请求。
 *
 * @author os-platform
 */
@Data
@Schema(description = "普通上传预签名请求")
public class PresignUploadDTO {

    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名不能超过 255 个字符")
    @Pattern(regexp = "^[^\\p{Cntrl}]+$", message = "文件名不能包含控制字符")
    @Schema(description = "原始文件名（仅展示）", example = "receipt.png",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String fileName;

    @NotNull(message = "文件大小不能为空")
    @Positive(message = "文件大小必须大于 0")
    @Schema(description = "文件大小（字节）", example = "102400", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long size;

    @NotBlank(message = "Content-Type 不能为空")
    @Size(max = 128, message = "Content-Type 不能超过 128 个字符")
    @Schema(description = "内容类型，必须命中应用白名单", example = "image/png",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String contentType;

    @Pattern(regexp = "^[a-f0-9]{64}$", message = "sha256 必须为 64 位小写十六进制")
    @Schema(description = "整文件 SHA-256（可选，缺失则放弃秒传）",
            example = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08")
    private String sha256;

    @Pattern(regexp = "^[A-Za-z0-9._-]{1,128}$", message = "bizKey 仅允许 [A-Za-z0-9._-]，最长 128")
    @Schema(description = "业务文件键（可选，应用内活跃态唯一）", example = "receipt-2026-12")
    private String bizKey;

    @Pattern(regexp = "^(private|public)$", message = "visibility 仅允许 private 或 public")
    @Schema(description = "可见性：private 私有（缺省，预签名短时访问）；public 公开（公开桶永久直链，适合头像等静态资源）",
            example = "private", allowableValues = {"private", "public"})
    private String visibility;
}
