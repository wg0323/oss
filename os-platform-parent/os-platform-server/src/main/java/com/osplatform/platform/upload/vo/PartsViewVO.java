package com.osplatform.platform.upload.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 断点续传视图：以 MinIO ListParts 实时结果为准。
 *
 * @author os-platform
 */
@Data
@Schema(description = "分片进度视图")
public class PartsViewVO {

    @Schema(description = "MinIO 分片上传ID", example = "2~k1l2m3n4")
    private String uploadId;

    @Schema(description = "分片大小（字节）", example = "8388608")
    private Integer partSize;

    @Schema(description = "分片数量", example = "128")
    private Integer partCount;

    @Schema(description = "已上传分片")
    private List<UploadedPartVO> uploaded;

    @Schema(description = "缺失分片号（升序）", example = "[3,4]")
    private List<Integer> missing;
}
