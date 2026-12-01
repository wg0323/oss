package com.osplatform.platform.file.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 物理对象与引用计数。
 *
 * @author os-platform
 */
@Data
@TableName("os_object")
public class OsObject {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String objectKey;

    private String bucket;

    private String sha256;

    private Long size;

    /**
     * 去引号；分片对象为复合 ETag。
     */
    private String etag;

    private String contentType;

    /**
     * 引用计数（AVAILABLE 文件记录数）。
     */
    private Integer refCount;

    /**
     * 1-ACTIVE，2-RECLAIMED。
     */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
