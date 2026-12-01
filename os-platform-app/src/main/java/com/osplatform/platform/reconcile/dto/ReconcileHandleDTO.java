package com.osplatform.platform.reconcile.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 对账条目处置请求。
 *
 * @author os-platform
 */
@Data
@Schema(description = "对账条目处置请求")
public class ReconcileHandleDTO {

    @NotBlank(message = "处置动作不能为空")
    @Pattern(regexp = "^(DELETE_ORPHAN|IGNORE|MARK_ABNORMAL|ABORT_SESSION)$",
            message = "不支持的处置动作")
    @Schema(description = "处置动作：DELETE_ORPHAN-删除孤儿对象，IGNORE-忽略，"
            + "MARK_ABNORMAL-标记异常，ABORT_SESSION-放弃无主会话",
            requiredMode = Schema.RequiredMode.REQUIRED, example = "IGNORE")
    private String action;

    @Size(max = 255, message = "处置说明不能超过 255 个字符")
    @Schema(description = "处置说明（可选，仅记日志）", example = "已确认对象来源")
    private String reason;
}
