package com.osplatform.platform.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * CSRF Token 响应。
 *
 * @author os-platform
 */
@Data
@AllArgsConstructor
@Schema(description = "CSRF Token")
public class CsrfVO {

    @Schema(description = "回传用请求头名", example = "X-XSRF-TOKEN")
    private String headerName;

    @Schema(description = "CSRF Token 值")
    private String token;
}
