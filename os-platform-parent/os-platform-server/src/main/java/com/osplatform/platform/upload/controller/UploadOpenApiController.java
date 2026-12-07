package com.osplatform.platform.upload.controller;

import com.osplatform.platform.common.Result;
import com.osplatform.platform.framework.idempotent.Idempotent;
import com.osplatform.platform.file.vo.FileVO;
import com.osplatform.platform.framework.security.AppPrincipal;
import com.osplatform.platform.upload.dto.AbortDTO;
import com.osplatform.platform.upload.dto.CompleteDTO;
import com.osplatform.platform.upload.dto.MultipartInitDTO;
import com.osplatform.platform.upload.dto.PartsPresignDTO;
import com.osplatform.platform.upload.service.UploadService;
import com.osplatform.platform.upload.vo.InitVO;
import com.osplatform.platform.upload.vo.PartUrlVO;
import com.osplatform.platform.upload.vo.PartsViewVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * OpenAPI 文件上传接口（分片上传通道）。
 *
 * @author os-platform
 */
@Tag(name = "OpenAPI-分片上传", description = "init / parts presign / 断点续传 / complete / abort")
@RestController
@RequestMapping("/openapi/v1/files/multipart")
@RequiredArgsConstructor
public class UploadOpenApiController {

    private final UploadService uploadService;

    @Operation(summary = "初始化分片上传",
            description = "秒传命中或 bizKey 已可用时 uploadId 为空；requestId 业务幂等；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "返回 fileId/uploadId/partSize/partCount 或秒传结果")
    @Idempotent
    @PostMapping("/init")
    public Result<InitVO> init(@AuthenticationPrincipal AppPrincipal principal,
                               @Valid @RequestBody MultipartInitDTO dto) {
        return Result.success(uploadService.init(principal.getAppId(), dto));
    }

    @Operation(summary = "批量签发分片预签名", description = "每批 ≤50 片，可随时续签且不产生新会话；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "返回分片预签名 URL 列表")
    @Idempotent
    @PostMapping("/{fileId}/parts/presign")
    public Result<List<PartUrlVO>> presignParts(
            @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "文件ID") @PathVariable("fileId") String fileId,
            @Valid @RequestBody PartsPresignDTO dto) {
        return Result.success(uploadService.presignParts(principal.getAppId(), fileId, dto));
    }

    @Operation(summary = "查询分片进度", description = "以 MinIO ListParts 实时结果为准，返回已传与缺失分片")
    @ApiResponse(responseCode = "200", description = "返回分片进度")
    @GetMapping("/{fileId}/parts")
    public Result<PartsViewVO> listParts(
            @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "文件ID") @PathVariable("fileId") String fileId) {
        return Result.success(uploadService.listParts(principal.getAppId(), fileId));
    }

    @Operation(summary = "完成分片上传",
            description = "服务端 ListParts 逐片核对，不一致返回 40905 及差异明细；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "返回文件元数据")
    @Idempotent
    @PostMapping("/{fileId}/complete")
    public Result<FileVO> complete(
            @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "文件ID") @PathVariable("fileId") String fileId,
            @Valid @RequestBody CompleteDTO dto) {
        return Result.success(uploadService.complete(principal.getAppId(), fileId, dto));
    }

    @Operation(summary = "放弃分片上传", description = "释放已传分片与配额预占；已放弃时幂等返回成功；需携带 Idempotency-Key 与 Content-Digest")
    @ApiResponse(responseCode = "200", description = "放弃成功")
    @Idempotent
    @PostMapping("/{fileId}/abort")
    public Result<Void> abort(
            @AuthenticationPrincipal AppPrincipal principal,
            @Parameter(description = "文件ID") @PathVariable("fileId") String fileId,
            @Valid @RequestBody AbortDTO dto) {
        uploadService.abort(principal.getAppId(), fileId, dto);
        return Result.success();
    }
}
