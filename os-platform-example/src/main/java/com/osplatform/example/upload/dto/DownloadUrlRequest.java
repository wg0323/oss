package com.osplatform.example.upload.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 获取下载 URL 请求。
 *
 * @author os-platform
 */
@Data
public class DownloadUrlRequest {

    @NotBlank(message = "fileId 不能为空")
    @Size(max = 36, message = "fileId 最长 36 字符")
    private String fileId;

    @Min(value = 60, message = "有效期不能小于 60 秒")
    @Max(value = 3600, message = "有效期不能超过 3600 秒")
    private Integer expires;

    @Pattern(regexp = "^(inline|attachment)$", message = "disposition 仅允许 inline 或 attachment")
    private String disposition;
}
