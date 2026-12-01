package com.osplatform.platform.quota.controller;

import com.osplatform.platform.common.Result;
import com.osplatform.platform.quota.service.QuotaService;
import com.osplatform.platform.quota.vo.QuotaOverviewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 管理端配额看板。
 *
 * @author os-platform
 */
@Tag(name = "管理端-配额看板", description = "全部应用的配额、已用、预占与最近校准时间")
@RestController
@RequestMapping("/admin/v1/quota")
@RequiredArgsConstructor
public class QuotaAdminController {

    private final QuotaService quotaService;

    @Operation(summary = "配额看板", description = "返回全部应用的容量/文件数配额与用量；无配额行的应用用量为空")
    @ApiResponse(responseCode = "200", description = "返回看板列表")
    @GetMapping("/overview")
    public Result<List<QuotaOverviewVO>> overview() {
        return Result.success(quotaService.overview());
    }
}
