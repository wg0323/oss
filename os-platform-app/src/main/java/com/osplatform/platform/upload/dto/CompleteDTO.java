package com.osplatform.platform.upload.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 完成分片上传请求：客户端上报它与分片对应的 ETag，服务端以 ListParts 为准核对。
 *
 * @author os-platform
 */
@Data
@Schema(description = "完成分片上传请求")
public class CompleteDTO {

    @NotEmpty(message = "parts 不能为空")
    @Size(max = 10000, message = "分片数不能超过 10000")
    @Valid
    @Schema(description = "按 partNumber 升序提交的分片清单", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<PartETagDTO> parts;
}
