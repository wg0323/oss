package com.osplatform.platform.reconcile.controller;

import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.idempotent.Idempotent;
import com.osplatform.platform.reconcile.dto.ReconcileHandleDTO;
import com.osplatform.platform.reconcile.service.ReconcileService;
import com.osplatform.platform.reconcile.vo.ReconcileItemVO;
import com.osplatform.platform.reconcile.vo.ReconcileSummaryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 管理端对账报告接口：汇总、条目与人工处置。
 *
 * @author os-platform
 */
@Tag(name = "管理端-对账报告", description = "对账汇总、条目查询与处置（删除孤儿/忽略/标记异常/放弃无主会话）")
@Validated
@RestController
@RequestMapping("/admin/v1/reconcile")
@RequiredArgsConstructor
public class ReconcileAdminController {

    private final ReconcileService reconcileService;

    @Operation(summary = "对账汇总", description = "按日期返回六类数量与待处理/已忽略/已处置数；缺省为当天")
    @ApiResponse(responseCode = "200", description = "返回汇总")
    @GetMapping("/summary")
    public Result<ReconcileSummaryVO> summary(
            @Parameter(description = "对账日期（yyyy-MM-dd），缺省为当天")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @RequestParam(required = false) LocalDate date) {
        return Result.success(reconcileService.summarize(resolveDate(date)));
    }

    @Operation(summary = "对账条目分页", description = "按类型与状态筛选；缺省日期为当天")
    @ApiResponse(responseCode = "200", description = "返回分页条目列表")
    @GetMapping("/items")
    public Result<PageResult<ReconcileItemVO>> items(
            @Parameter(description = "对账日期（yyyy-MM-dd），缺省为当天")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            @RequestParam(required = false) LocalDate date,
            @Parameter(description = "类型：1-孤儿对象，2-幽灵记录，3-内容不一致，4-无主会话，5-COMPLETING卡死，6-引用计数异常")
            @RequestParam(required = false) Integer itemType,
            @Parameter(description = "状态：1-待处理，2-已忽略，3-已处置")
            @RequestParam(required = false) Integer status,
            @Parameter(description = "页码，从 1 起") @Min(1) @RequestParam(defaultValue = "1") int pageNo,
            @Parameter(description = "每页条数，最多 100") @Min(1) @Max(100)
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(reconcileService.pageItems(
                resolveDate(date), itemType, status, pageNo, pageSize));
    }

    @Operation(summary = "处置对账条目",
            description = "DELETE_ORPHAN 仅限孤儿对象并复核后删除；ABORT_SESSION 仅限无主会话；"
                    + "处置落审计；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "处置成功")
    @Idempotent
    @PostMapping("/items/{id}/handle")
    public Result<Void> handle(
            @Parameter(description = "条目ID") @PathVariable("id") Long id,
            @Valid @RequestBody ReconcileHandleDTO dto) {
        reconcileService.handle(id, dto);
        return Result.success();
    }

    private LocalDate resolveDate(LocalDate date) {
        return date == null ? LocalDate.now() : date;
    }
}
