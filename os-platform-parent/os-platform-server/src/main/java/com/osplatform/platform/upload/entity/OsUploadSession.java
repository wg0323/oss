package com.osplatform.platform.upload.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分片上传会话。
 *
 * @author os-platform
 */
@Data
@TableName("os_upload_session")
public class OsUploadSession {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long appId;

    private String fileId;

    /**
     * MinIO 分片上传 ID。
     */
    private String uploadId;

    private Integer partSize;

    private Integer partCount;

    private String bizKey;

    /**
     * 业务请求 ID，同参重复提交返回同一会话。
     */
    private String requestId;

    /**
     * 1-进行中，2-已完成，3-已放弃，4-已过期。
     */
    private Integer status;

    private LocalDateTime expireAt;

    private LocalDateTime lastActivityTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
