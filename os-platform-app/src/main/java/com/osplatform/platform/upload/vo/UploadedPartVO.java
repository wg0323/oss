package com.osplatform.platform.upload.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 已上传分片摘要。
 *
 * @author os-platform
 */
@Data
@Schema(description = "已上传分片摘要")
public class UploadedPartVO {

    @Schema(description = "分片号（1 起）", example = "1")
    private Integer partNumber;

    @Schema(description = "分片大小（字节）", example = "8388608")
    private Long size;

    @Schema(description = "分片 ETag（已去引号，续传 complete 时上报）",
            example = "915b9f343910f0dd4bf25f7a97782439")
    private String etag;
}
