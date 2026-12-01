package com.osplatform.platform.upload.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 分片上传初始化结果；秒传命中时 uploadId/partSize/partCount 为空。
 *
 * @author os-platform
 */
@Data
@Schema(description = "分片上传初始化结果")
public class InitVO {

    @Schema(description = "文件ID（UUIDv7）", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "是否秒传命中（true 时无需上传）", example = "false")
    private Boolean instant;

    @Schema(description = "MinIO 分片上传ID", example = "2~k1l2m3n4")
    private String uploadId;

    @Schema(description = "分片大小（字节，平台下发，客户端不得自定）", example = "8388608")
    private Integer partSize;

    @Schema(description = "分片数量", example = "128")
    private Integer partCount;

    @Schema(description = "会话过期时间（最后活动+24h）", example = "2026-12-02T10:15:30+08:00")
    private LocalDateTime expireAt;

    @Schema(description = "已上传分片摘要（仅续传复用返回）")
    private List<UploadedPartVO> uploadedParts;
}
