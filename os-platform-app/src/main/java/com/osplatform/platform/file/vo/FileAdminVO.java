package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理端文件列表行（含应用ID）。
 *
 * @author os-platform
 */
@Data
@Schema(description = "管理端文件行")
public class FileAdminVO {

    @Schema(description = "文件ID", example = "0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String fileId;

    @Schema(description = "应用ID", type = "string", example = "1000000000000000001")
    private Long appId;

    @Schema(description = "原始文件名", example = "receipt.png")
    private String fileName;

    @Schema(description = "内容类型", example = "image/png")
    private String contentType;

    @Schema(description = "文件大小（字节）", example = "102400")
    private Long size;

    @Schema(description = "整文件 SHA-256")
    private String sha256;

    @Schema(description = "业务文件键", example = "receipt-2026-12")
    private String bizKey;

    @Schema(description = "可见性：private 私有 / public 公开", example = "private")
    private String visibility;

    @Schema(description = "公开访问直链，仅公开文件返回", example = "https://cdn.example.com/ab/0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b")
    private String publicUrl;

    @Schema(description = "状态：PENDING/UPLOADING/COMPLETING/AVAILABLE/DELETED/EXPIRED/ABORTED/FAILED",
            example = "AVAILABLE")
    private String status;

    @Schema(description = "创建时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime createTime;

    @Schema(description = "更新时间", example = "2026-12-01T10:15:30+08:00")
    private LocalDateTime updateTime;
}
