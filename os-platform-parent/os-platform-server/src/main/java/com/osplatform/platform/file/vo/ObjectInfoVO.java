package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物理对象信息（仅管理端详情展示）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "物理对象信息")
public class ObjectInfoVO {

    @Schema(description = "对象键")
    private String objectKey;

    @Schema(description = "桶名", example = "os-platform")
    private String bucket;

    @Schema(description = "MinIO ETag（去引号，分片对象为复合格式）")
    private String etag;

    @Schema(description = "引用计数", example = "1")
    private Integer refCount;

    @Schema(description = "对象状态：1-ACTIVE，2-RECLAIMED", example = "1")
    private Integer status;

    @Schema(description = "对象大小（字节）", example = "102400")
    private Long size;

    @Schema(description = "内容类型", example = "image/png")
    private String contentType;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;
}
