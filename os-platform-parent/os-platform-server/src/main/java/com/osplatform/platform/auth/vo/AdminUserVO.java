package com.osplatform.platform.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理端当前用户。
 *
 * @author os-platform
 */
@Data
@Schema(description = "管理端用户信息")
public class AdminUserVO {

    @Schema(description = "用户ID（字符串输出）", type = "string", example = "1")
    private Long id;

    @Schema(description = "登录名", example = "admin")
    private String username;

    @Schema(description = "角色", example = "ADMIN")
    private String role;

    @Schema(description = "最后登录时间", example = "2026-11-30T10:15:30+08:00")
    private LocalDateTime lastLoginTime;
}
