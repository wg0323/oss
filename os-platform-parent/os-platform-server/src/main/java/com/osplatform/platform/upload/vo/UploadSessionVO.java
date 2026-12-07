package com.osplatform.platform.upload.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 上传会话（管理端）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "上传会话")
public class UploadSessionVO {

    @Schema(description = "会话ID", type = "string", example = "1000000000000000001")
    private Long id;

    @Schema(description = "应用ID", type = "string", example = "1000000000000000002")
    private Long appId;

    @Schema(description = "文件ID", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "MinIO 分片上传ID")
    private String uploadId;

    @Schema(description = "分片大小（字节）", example = "8388608")
    private Integer partSize;

    @Schema(description = "分片数量", example = "128")
    private Integer partCount;

    @Schema(description = "业务文件键")
    private String bizKey;

    @Schema(description = "状态：1-进行中，2-已完成，3-已放弃，4-已过期", example = "1")
    private Integer status;

    @Schema(description = "状态文案", example = "进行中")
    private String statusText;

    @Schema(description = "过期时间", example = "2026-12-02T10:15:30+08:00")
    private LocalDateTime expireAt;

    @Schema(description = "最后活动时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime lastActivityTime;

    @Schema(description = "创建时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime createTime;
}
