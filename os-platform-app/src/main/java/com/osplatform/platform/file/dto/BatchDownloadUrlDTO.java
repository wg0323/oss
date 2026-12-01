package com.osplatform.platform.file.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 批量签发下载 URL 请求，任一条目不可用则整体失败。
 *
 * @author os-platform
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "批量下载 URL 请求")
public class BatchDownloadUrlDTO extends DownloadUrlQueryDTO {

    @NotEmpty(message = "fileIds 不能为空")
    @Size(max = 50, message = "单批最多 50 个文件")
    @Schema(description = "文件ID列表（≤50，全有或全无）",
            example = "[\"0193a1b2-c3d4-7e5f-8a9b-0c1d2e3f4a5b\"]", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<@NotBlank(message = "fileId 不能为空") @Size(max = 36, message = "fileId 最长 36 字符") String> fileIds;
}
