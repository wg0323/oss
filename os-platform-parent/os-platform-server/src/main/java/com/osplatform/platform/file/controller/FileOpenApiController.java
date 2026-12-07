package com.osplatform.platform.file.controller;

import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.idempotent.Idempotent;
import com.osplatform.platform.file.dto.BatchDownloadUrlDTO;
import com.osplatform.platform.file.dto.DownloadUrlQueryDTO;
import com.osplatform.platform.file.dto.PresignUploadDTO;
import com.osplatform.platform.file.service.FileService;
import com.osplatform.platform.file.vo.BatchDownloadUrlVO;
import com.osplatform.platform.file.vo.DownloadUrlVO;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.file.vo.PresignUploadVO;
import com.osplatform.platform.framework.security.AppPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * OpenAPI 文件接口：普通上传、元数据、下载 URL、软删与恢复。
 *
 * @author os-platform
 */
@Tag(name = "OpenAPI-文件", description = "普通上传、元数据、下载 URL、软删与恢复")
@Validated
@RestController
@RequestMapping("/openapi/v1/files")
@RequiredArgsConstructor
public class FileOpenApiController {

    private final FileService fileService;

    @Operation(summary = "普通上传预签名",
            description = "校验类型/大小/通道；秒传命中返回 instant=true 且无 URL；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "返回 fileId 与 PUT URL（或秒传结果）")
    @Idempotent
    @PostMapping("/presign-upload")
    public Result<PresignUploadVO> presignUpload(@AuthenticationPrincipal AppPrincipal principal,
                                                 @Valid @RequestBody PresignUploadDTO dto) {
        return Result.success(fileService.presignUpload(principal.getAppId(), dto));
    }

    @Operation(summary = "确认普通上传",
            description = "HEAD 核对大小与 Content-Type 后置 AVAILABLE；重复调用幂等返回；需携带 Idempotency-Key")
    @ApiResponse(responseCode = "200", description = "返回文件元数据")
    @Idempotent
    @PostMapping("/{fileId}/confirm")
    public Result<FileVO> confirm(@AuthenticationPrincipal AppPrincipal principal,
                                  @Parameter(description = "文件ID") @PathVariable("fileId") String fileId) {
        return Result.success(fileService.confirm(principal.getAppId(), fileId));
    }

    @Operation(summary = "查询文件元数据", description = "仅限本应用文件；不存在或越权统一返回 40401，不泄露存在性")
    @ApiResponse(responseCode = "200", description = "返回文件元数据")
    @GetMapping("/{fileId}")
    public Result<FileVO> getFile(@AuthenticationPrincipal AppPrincipal principal,
                                  @Parameter(description = "文件ID") @PathVariable("fileId") String fileId) {
        return Result.success(fileService.getFile(principal.getAppId(), fileId));
    }

    @Operation(summary = "按业务键查询文件", description = "仅返回 AVAILABLE 记录，供业务丢失 fileId 时找回")
    @ApiResponse(responseCode = "200", description = "返回文件元数据")
    @GetMapping("/by-biz-key/{bizKey}")
    public Result<FileVO> getByBizKey(
            @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "业务文件键")
            @Pattern(regexp = "^[A-Za-z0-9._-]{1,128}$", message = "bizKey 仅允许 [A-Za-z0-9._-]，最长 128")
            @PathVariable("bizKey") String bizKey) {
        return Result.success(fileService.getByBizKey(principal.getAppId(), bizKey));
    }

    @Operation(summary = "签发下载 URL",
            description = "仅 AVAILABLE；attachment 注入原始文件名（RFC 5987）；operator/bizTraceId 仅写审计，不参与鉴权")
    @ApiResponse(responseCode = "200", description = "返回预签名 GET URL 与过期时间")
    @GetMapping("/{fileId}/download-url")
    public Result<DownloadUrlVO> downloadUrl(
            @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "文件ID") @PathVariable("fileId") String fileId,
            @Parameter(description = "有效期（秒），60–3600，缺省取平台默认")
            @Min(value = 60, message = "有效期不能小于 60 秒")
            @Max(value = 3600, message = "有效期不能超过 3600 秒")
            @RequestParam(value = "expires", required = false) Integer expires,
            @Parameter(description = "inline 内联预览 / attachment 附件下载，缺省 inline")
            @Pattern(regexp = "^(inline|attachment)$", message = "disposition 仅允许 inline 或 attachment")
            @RequestParam(value = "disposition", required = false) String disposition,
            @Parameter(description = "业务操作人（仅写审计）")
            @Size(max = 64, message = "operator 不能超过 64 个字符")
            @RequestParam(value = "operator", required = false) String operator,
            @Parameter(description = "业务跟踪ID（仅写审计）")
            @Size(max = 64, message = "bizTraceId 不能超过 64 个字符")
            @RequestParam(value = "bizTraceId", required = false) String bizTraceId) {
        DownloadUrlQueryDTO query = new DownloadUrlQueryDTO();
        query.setExpires(expires);
        query.setDisposition(disposition);
        query.setOperator(operator);
        query.setBizTraceId(bizTraceId);
        return Result.success(fileService.downloadUrl(principal.getAppId(), fileId, query));
    }

    @Operation(summary = "批量签发下载 URL",
            description = "单批 ≤50，全有或全无：任一文件不存在或不可用则整体失败；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "返回与请求顺序一致的 URL 列表")
    @Idempotent
    @PostMapping("/download-urls")
    public Result<BatchDownloadUrlVO> downloadUrls(@AuthenticationPrincipal AppPrincipal principal,
                                                   @Valid @RequestBody BatchDownloadUrlDTO dto) {
        return Result.success(fileService.downloadUrls(principal.getAppId(), dto));
    }

    @Operation(summary = "软删文件", description = "DELETED 幂等成功；非 AVAILABLE 状态返回 40902")
    @ApiResponse(responseCode = "200", description = "删除成功")
    @DeleteMapping("/{fileId}")
    public Result<Void> delete(@AuthenticationPrincipal AppPrincipal principal,
                               @Parameter(description = "文件ID") @PathVariable("fileId") String fileId) {
        fileService.delete(principal.getAppId(), fileId);
        return Result.success();
    }

    @Operation(summary = "回收站恢复",
            description = "保留期内 DELETED→AVAILABLE；超期 40902，配额不足 429；需携带 Idempotency-Key")
    @ApiResponse(responseCode = "200", description = "返回文件元数据")
    @Idempotent
    @PostMapping("/{fileId}/restore")
    public Result<FileVO> restore(@AuthenticationPrincipal AppPrincipal principal,
                                  @Parameter(description = "文件ID") @PathVariable("fileId") String fileId) {
        return Result.success(fileService.restore(principal.getAppId(), fileId));
    }
}
