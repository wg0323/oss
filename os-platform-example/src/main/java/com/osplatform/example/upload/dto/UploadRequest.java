package com.osplatform.example.upload.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 建立上传会话请求；bizKey 用于断点续传，sha256 用于秒传。
 *
 * @author os-platform
 */
@Data
public class UploadRequest {

    @NotBlank(message = "文件名不能为空")
    @Size(max = 255, message = "文件名不能超过 255 个字符")
    private String fileName;

    @NotNull(message = "文件大小不能为空")
    @Positive(message = "文件大小必须大于 0")
    private Long size;

    @NotBlank(message = "Content-Type 不能为空")
    @Size(max = 128, message = "Content-Type 不能超过 128 个字符")
    private String contentType;

    @Pattern(regexp = "^[A-Za-z0-9._-]{1,128}$", message = "bizKey 仅允许 [A-Za-z0-9._-]，最长 128")
    private String bizKey;

    @Pattern(regexp = "^[a-f0-9]{64}$", message = "sha256 必须为 64 位小写十六进制")
    private String sha256;

    @Pattern(regexp = "^(private|public)$", message = "visibility 仅允许 private 或 public")
    private String visibility;
}
