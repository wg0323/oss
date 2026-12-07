package com.osplatform.platform.app.controller;

import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.app.vo.AppConfigVO;
import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * OpenAPI 应用约束接口，SDK 缓存后用于选择上传通道。
 *
 * @author os-platform
 */
@Tag(name = "OpenAPI-应用配置", description = "应用约束查询")
@RestController
@RequestMapping("/openapi/v1/app")
@RequiredArgsConstructor
public class AppOpenApiController {

    private final AppService appService;

    @Operation(summary = "应用约束", description = "返回阈值、单文件上限、秒传开关与 MIME 白名单，SDK 缓存 5 分钟")
    @ApiResponse(responseCode = "200", description = "返回应用约束")
    @GetMapping("/config")
    public Result<AppConfigVO> config(@AuthenticationPrincipal AppPrincipal principal) {
        return Result.success(appService.getOpenApiConfig(principal.getAppId()));
    }
}
