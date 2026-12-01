package com.osplatform.platform.upload.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分片审计记录，正确性以 MinIO ListParts 为准。
 *
 * @author os-platform
 */
@Data
@TableName("os_upload_part")
public class OsUploadPart {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String fileId;

    private Integer partNumber;

    private String etag;

    private Long size;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
