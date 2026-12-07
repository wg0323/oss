package com.osplatform.platform.file.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 下载 URL 签发参数（单文件与批量共用）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "下载 URL 签发参数")
public class DownloadUrlQueryDTO {

    @Min(value = 60, message = "有效期不能小于 60 秒")
    @Max(value = 3600, message = "有效期不能超过 3600 秒")
    @Schema(description = "有效期（秒），60–3600，缺省取平台默认 300", example = "300")
    private Integer expires;

    @Pattern(regexp = "^(inline|attachment)$", message = "disposition 仅允许 inline 或 attachment")
    @Schema(description = "Content-Disposition：inline-内联预览，attachment-附件下载（注入原始文件名）；缺省 inline",
            example = "attachment")
    private String disposition;

    @Size(max = 64, message = "operator 不能超过 64 个字符")
    @Schema(description = "业务操作人（仅写入审计，不参与鉴权）", example = "user-1001")
    private String operator;

    @Size(max = 64, message = "bizTraceId 不能超过 64 个字符")
    @Schema(description = "业务跟踪ID（仅写入审计，不参与鉴权）", example = "trace-20261201-001")
    private String bizTraceId;
}
