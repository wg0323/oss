package com.osplatform.platform.app.controller;

import com.osplatform.platform.app.dto.AppCreateDTO;
import com.osplatform.platform.app.dto.AppUpdateDTO;
import com.osplatform.platform.app.service.AppService;
import com.osplatform.platform.app.vo.AppSecretVO;
import com.osplatform.platform.app.vo.AppVO;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.idempotent.Idempotent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端应用管理接口。
 *
 * @author os-platform
 */
@Tag(name = "管理端-应用管理", description = "应用（租户）的创建、编辑、启停与密钥重置")
@RestController
@RequestMapping("/admin/v1/apps")
@RequiredArgsConstructor
public class AppAdminController {

    private final AppService appService;

    @Operation(summary = "应用分页列表", description = "按名称前缀与状态筛选，按创建时间倒序")
    @ApiResponse(responseCode = "200", description = "返回分页应用列表")
    @GetMapping
    public Result<PageResult<AppVO>> page(
            @Parameter(description = "应用名称前缀") @RequestParam(required = false) String appNamePrefix,
            @Parameter(description = "状态：1-启用，0-禁用") @RequestParam(required = false) Integer status,
            @Parameter(description = "页码，从 1 起") @RequestParam(defaultValue = "1") int pageNo,
            @Parameter(description = "每页条数，最多 100") @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(appService.pageApps(appNamePrefix, status, pageNo, pageSize));
    }

    @Operation(summary = "应用详情", description = "不返回密钥")
    @ApiResponse(responseCode = "200", description = "返回应用信息")
    @GetMapping("/{id}")
    public Result<AppVO> detail(
            @Parameter(description = "应用ID") @PathVariable("id") Long id) {
        return Result.success(appService.getApp(id));
    }

    @Operation(summary = "新建应用", description = "创建后初始化配额行，密钥仅本次返回；需携带 Idempotency-Key")
    @ApiResponse(responseCode = "200", description = "返回应用ID、AppKey 与密钥明文")
    @Idempotent
    @PostMapping
    public Result<AppSecretVO> create(@Valid @RequestBody AppCreateDTO dto) {
        return Result.success(appService.createApp(dto));
    }

    @Operation(summary = "编辑应用", description = "AppKey 与密钥不可修改；需携带 Idempotency-Key")
    @ApiResponse(responseCode = "200", description = "返回更新后的应用信息")
    @Idempotent
    @PutMapping("/{id}")
    public Result<AppVO> update(
            @Parameter(description = "应用ID") @PathVariable("id") Long id,
            @Valid @RequestBody AppUpdateDTO dto) {
        return Result.success(appService.updateApp(id, dto));
    }

    @Operation(summary = "启用应用", description = "恢复 OpenAPI 调用能力，密钥保持不变")
    @ApiResponse(responseCode = "200", description = "启用成功")
    @Idempotent
    @PostMapping("/{id}/enable")
    public Result<Void> enable(
            @Parameter(description = "应用ID") @PathVariable("id") Long id) {
        appService.changeStatus(id, true);
        return Result.success();
    }

    @Operation(summary = "禁用应用", description = "全部 OpenAPI 调用返回 40301，已签发预签名 URL 在有效期内仍可使用")
    @ApiResponse(responseCode = "200", description = "禁用成功")
    @Idempotent
    @PostMapping("/{id}/disable")
    public Result<Void> disable(
            @Parameter(description = "应用ID") @PathVariable("id") Long id) {
        appService.changeStatus(id, false);
        return Result.success();
    }

    @Operation(summary = "重置密钥", description = "旧密钥立即失效，新密钥仅本次返回；需携带 Idempotency-Key")
    @ApiResponse(responseCode = "200", description = "返回应用ID、AppKey 与新密钥明文")
    @Idempotent
    @PostMapping("/{id}/secret-reset")
    public Result<AppSecretVO> resetSecret(
            @Parameter(description = "应用ID") @PathVariable("id") Long id) {
        return Result.success(appService.resetSecret(id));
    }
}
