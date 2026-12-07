package com.osplatform.platform.audit.controller;

import com.osplatform.platform.audit.dto.AuditQueryDTO;
import com.osplatform.platform.audit.service.AuditService;
import com.osplatform.platform.audit.vo.AuditLogVO;
import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 管理端审计日志查询（只读）。
 *
 * @author os-platform
 */
@Tag(name = "管理端-审计日志", description = "操作审计查询（应用/文件/动作/结果/时间范围）")
@Validated
@RestController
@RequestMapping("/admin/v1/audits")
@RequiredArgsConstructor
public class AuditAdminController {

    private final AuditService auditService;

    @Operation(summary = "审计日志分页", description = "按时间倒序；fileId 精确匹配，动作与结果可选筛选")
    @ApiResponse(responseCode = "200", description = "返回分页审计列表")
    @GetMapping
    public Result<PageResult<AuditLogVO>> page(
            @Parameter(description = "应用ID") @RequestParam(required = false) Long appId,
            @Parameter(description = "文件ID（精确）") @RequestParam(required = false) String fileId,
            @Parameter(description = "动作码，如 DOWNLOAD_URL") @RequestParam(required = false) String action,
            @Parameter(description = "结果：1-成功，0-失败") @RequestParam(required = false) Integer result,
            @Parameter(description = "起始时间（ISO-8601）")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @RequestParam(required = false) LocalDateTime startTime,
            @Parameter(description = "截止时间（ISO-8601）")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @RequestParam(required = false) LocalDateTime endTime,
            @Parameter(description = "页码，从 1 起") @Min(1) @RequestParam(defaultValue = "1") int pageNo,
            @Parameter(description = "每页条数，最多 100") @Min(1) @Max(100)
            @RequestParam(defaultValue = "20") int pageSize) {
        AuditQueryDTO query = new AuditQueryDTO();
        query.setAppId(appId);
        query.setFileId(fileId);
        query.setAction(action);
        query.setResult(result);
        query.setStartTime(startTime);
        query.setEndTime(endTime);
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        return Result.success(auditService.page(query));
    }
}
