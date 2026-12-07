package com.osplatform.platform.app.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 应用（租户）。
 *
 * @author os-platform
 */
@Data
@TableName("os_app")
public class OsApp {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String appName;

    private String appKey;

    /**
     * AES-GCM 密文，禁止明文落库。
     */
    private String appSecretEnc;

    /**
     * 1-启用，0-禁用。
     */
    private Integer status;

    private Long quotaBytes;

    private Long quotaFiles;

    private Long maxFileSize;

    /**
     * MIME 白名单 JSON 数组字符串。
     */
    private String allowedTypes;

    private Integer multipartThreshold;

    /**
     * 秒传开关：1-开启，0-关闭。
     */
    private Integer isInstantUploadEnabled;

    private String remark;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
