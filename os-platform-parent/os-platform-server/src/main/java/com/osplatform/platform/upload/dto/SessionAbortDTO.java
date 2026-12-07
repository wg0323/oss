package com.osplatform.platform.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 管理端手动放弃上传会话请求。
 *
 * @author os-platform
 */
@Data
@Schema(description = "管理端放弃上传会话请求")
public class SessionAbortDTO {

    @NotBlank(message = "放弃原因不能为空")
    @Size(max = 255, message = "放弃原因不能超过 255 个字符")
    @Schema(description = "放弃原因（必填，记日志）", example = "业务确认不再续传",
            requiredMode = Schema.RequiredMode.REQUIRED)
    private String reason;
}
