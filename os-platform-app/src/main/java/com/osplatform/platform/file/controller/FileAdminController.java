package com.osplatform.platform.file.controller;

import com.osplatform.platform.common.PageResult;
import com.osplatform.platform.common.Result;
import com.osplatform.platform.file.dto.FileQueryDTO;
import com.osplatform.platform.file.service.FileDetailService;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.vo.FileAdminDetailVO;
import com.osplatform.platform.file.vo.FileAdminVO;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/**
 * 管理端文件浏览：列表与详情。
 *
 * @author os-platform
 */
@Tag(name = "管理端-文件浏览", description = "文件列表筛选与详情（对象信息 + 最近审计 + 对账条目）")
@Validated
@RestController
@RequestMapping("/admin/v1/files")
@RequiredArgsConstructor
public class FileAdminController {

    private final FileService fileService;

    private final FileDetailService fileDetailService;

    @Operation(summary = "文件分页列表",
            description = "fileId/bizKey 精确匹配；fileNamePrefix 仅右模糊；按创建时间倒序")
    @ApiResponse(responseCode = "200", description = "返回分页文件列表")
    @GetMapping
    public Result<PageResult<FileAdminVO>> page(
            @Parameter(description = "应用ID") @RequestParam(required = false) Long appId,
            @Parameter(description = "状态码：1-PENDING...8-FAILED") @RequestParam(required = false) Integer status,
            @Parameter(description = "文件ID（精确）") @RequestParam(required = false) String fileId,
            @Parameter(description = "业务键（精确）") @RequestParam(required = false) String bizKey,
            @Parameter(description = "文件名前缀（右模糊）") @RequestParam(required = false) String fileNamePrefix,
            @Parameter(description = "创建时间起（ISO-8601）")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @RequestParam(required = false) LocalDateTime startTime,
            @Parameter(description = "创建时间止（ISO-8601）")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            @RequestParam(required = false) LocalDateTime endTime,
            @Parameter(description = "页码，从 1 起") @Min(1) @RequestParam(defaultValue = "1") int pageNo,
            @Parameter(description = "每页条数，最多 100") @Min(1) @Max(100)
            @RequestParam(defaultValue = "20") int pageSize) {
        FileQueryDTO query = new FileQueryDTO();
        query.setAppId(appId);
        query.setStatus(status);
        query.setFileId(fileId);
        query.setBizKey(bizKey);
        query.setFileNamePrefix(fileNamePrefix);
        query.setStartTime(startTime);
        query.setEndTime(endTime);
        query.setPageNo(pageNo);
        query.setPageSize(pageSize);
        return Result.success(fileService.pageFiles(query));
    }

    @Operation(summary = "文件详情", description = "文件元数据 + 物理对象信息 + 最近 20 条审计 + 相关对账条目")
    @ApiResponse(responseCode = "200", description = "返回文件详情")
    @GetMapping("/{fileId}")
    public Result<FileAdminDetailVO> detail(
            @Parameter(description = "文件ID") @PathVariable("fileId") String fileId) {
        return Result.success(fileDetailService.getDetail(fileId));
    }
}
