package com.osplatform.platform.file.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 批量下载 URL 结果，顺序与请求 fileIds 一致。
 *
 * @author os-platform
 */
@Data
@Schema(description = "批量下载 URL 结果")
public class BatchDownloadUrlVO {

    @Schema(description = "签发结果（与请求 fileIds 顺序一致）")
    private List<DownloadUrlItemVO> items;
}
