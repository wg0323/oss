package com.osplatform.example.upload.controller;

import com.osplatform.client.model.AppConfig;
import com.osplatform.client.model.DownloadUrl;
import com.osplatform.client.model.FileMeta;
import com.osplatform.client.model.PartUrl;
import com.osplatform.client.model.PartsView;
import com.osplatform.example.upload.dto.CompleteRequest;
import com.osplatform.example.upload.dto.DownloadUrlRequest;
import com.osplatform.example.upload.dto.PartsPresignRequest;
import com.osplatform.example.upload.dto.UploadRequest;
import com.osplatform.example.upload.service.ExampleUploadService;
import com.osplatform.example.upload.vo.UploadView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 浏览器直传示例接口：仅服务同源示例页，所有敏感调用由服务端签名。
 *
 * @author os-platform
 */
@RestController
@RequestMapping("/example")
@RequiredArgsConstructor
@Validated
public class ExampleUploadController {

    private static final String FIELD_STATUS = "status";

    private static final String STATUS_ABORTED = "ABORTED";

    private final ExampleUploadService uploadService;

    @GetMapping("/config")
    public AppConfig config() {
        return uploadService.config();
    }

    @PostMapping("/uploads")
    public UploadView create(@Valid @RequestBody UploadRequest request) {
        return uploadService.create(request);
    }

    @GetMapping("/uploads/{fileId}")
    public FileMeta fileMeta(@PathVariable("fileId") @NotBlank @Size(max = 36) String fileId) {
        return uploadService.fileMeta(fileId);
    }

    @PostMapping("/uploads/{fileId}/confirm")
    public FileMeta confirm(@PathVariable("fileId") @NotBlank @Size(max = 36) String fileId) {
        return uploadService.confirm(fileId);
    }

    @PostMapping("/uploads/{fileId}/parts/presign")
    public List<PartUrl> presignParts(@PathVariable("fileId") @NotBlank @Size(max = 36) String fileId,
                                      @Valid @RequestBody PartsPresignRequest request) {
        return uploadService.presignParts(fileId, request);
    }

    @GetMapping("/uploads/{fileId}/parts")
    public PartsView listParts(@PathVariable("fileId") @NotBlank @Size(max = 36) String fileId) {
        return uploadService.listParts(fileId);
    }

    @PostMapping("/uploads/{fileId}/complete")
    public FileMeta complete(@PathVariable("fileId") @NotBlank @Size(max = 36) String fileId,
                             @Valid @RequestBody CompleteRequest request) {
        return uploadService.complete(fileId, request);
    }

    @PostMapping("/uploads/{fileId}/abort")
    public Map<String, String> abort(@PathVariable("fileId") @NotBlank @Size(max = 36) String fileId) {
        uploadService.abort(fileId);
        return Collections.singletonMap(FIELD_STATUS, STATUS_ABORTED);
    }

    @PostMapping("/download-url")
    public DownloadUrl downloadUrl(@Valid @RequestBody DownloadUrlRequest request) {
        return uploadService.downloadUrl(request);
    }
}
