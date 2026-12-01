package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件元数据，不暴露 bucket/objectKey/etag/refCount。
 *
 * @author os-platform
 */
@Data
@Schema(description = "文件元数据")
public class FileVO {

    @Schema(description = "文件ID（UUIDv7）", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "原始文件名", example = "receipt.png")
    private String fileName;

    @Schema(description = "内容类型", example = "image/png")
    private String contentType;

    @Schema(description = "文件大小（字节）", example = "102400")
    private Long size;

    @Schema(description = "整文件 SHA-256", example = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08")
    private String sha256;

    @Schema(description = "业务文件键", example = "receipt-2026-12")
    private String bizKey;

    @Schema(description = "可见性：private 私有（预签名短时访问）/ public 公开（永久直链）", example = "private")
    private String visibility;

    @Schema(description = "公开访问直链，仅 visibility=public 时返回；永久有效，可直接用于 img/video 标签的 src",
            example = "https://cdn.example.com/ab/0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String publicUrl;

    @Schema(description = "状态：PENDING/UPLOADING/COMPLETING/AVAILABLE/DELETED/EXPIRED/ABORTED/FAILED",
            example = "AVAILABLE")
    private String status;

    @Schema(description = "创建时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime updateTime;
}
