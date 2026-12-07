package com.osplatform.platform.file.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理端文件查询条件。
 *
 * @author os-platform
 */
@Data
public class FileQueryDTO {

    private Long appId;

    private Integer status;

    private String fileId;

    private String bizKey;

    private String fileNamePrefix;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private int pageNo = 1;

    private int pageSize = 20;
}
