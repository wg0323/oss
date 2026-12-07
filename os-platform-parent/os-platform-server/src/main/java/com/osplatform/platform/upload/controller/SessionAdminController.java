package com.osplatform.platform.upload.controller;

import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.idempotent.Idempotent;
import com.osplatform.platform.upload.dto.SessionAbortDTO;
import com.osplatform.platform.upload.service.UploadService;
import com.osplatform.platform.upload.service.UploadSessionService;
import com.osplatform.platform.upload.vo.UploadSessionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端上传会话：列表与手动放弃。
 *
 * @author os-platform
 */
@Tag(name = "管理端-上传会话", description = "分片上传会话查询与手动放弃（原因必填）")
@Validated
@RestController
@RequestMapping("/admin/v1/sessions")
@RequiredArgsConstructor
public class SessionAdminController {

    private final UploadSessionService uploadSessionService;

    private final UploadService uploadService;

    @Operation(summary = "会话分页列表", description = "按应用/状态/文件ID筛选，按创建时间倒序")
    @ApiResponse(responseCode = "200", description = "返回分页会话列表")
    @GetMapping
    public Result<PageResult<UploadSessionVO>> page(
            @Parameter(description = "应用ID") @RequestParam(required = false) Long appId,
            @Parameter(description = "状态：1-进行中，2-已完成，3-已放弃，4-已过期")
            @RequestParam(required = false) Integer status,
            @Parameter(description = "文件ID（精确）") @RequestParam(required = false) String fileId,
            @Parameter(description = "页码，从 1 起") @Min(1) @RequestParam(defaultValue = "1") int pageNo,
            @Parameter(description = "每页条数，最多 100") @Min(1) @Max(100)
            @RequestParam(defaultValue = "20") int pageSize) {
        return Result.success(uploadSessionService.pageSessions(appId, status, fileId, pageNo, pageSize));
    }

    @Operation(summary = "手动放弃会话",
            description = "原因必填；已放弃幂等成功；释放配额预占并写审计；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "放弃成功")
    @Idempotent
    @PostMapping("/{id}/abort")
    public Result<Void> abort(
            @Parameter(description = "会话ID") @PathVariable("id") Long id,
            @Valid @RequestBody SessionAbortDTO dto) {
        uploadService.adminAbort(id, dto.getReason());
        return Result.success();
    }
}
