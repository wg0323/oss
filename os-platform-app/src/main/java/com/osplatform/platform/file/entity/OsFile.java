package com.osplatform.platform.file.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 文件记录，一次业务文件一条。
 *
 * <p>表字段 biz_key_active 为生成列（仅唯一索引用），不映射到实体。</p>
 *
 * @author os-platform
 */
@Data
@TableName("os_file")
public class OsFile {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * UUIDv7，对外唯一标识。
     */
    private String fileId;

    private Long appId;

    private String bizKey;

    private String objectKey;

    private String fileName;

    private String contentType;

    private Long size;

    private String sha256;

    /**
     * 可见性：0-私有（预签名短时访问），1-公开（公开桶永久直链）。
     */
    private Integer visibility;

    /**
     * 1-PENDING，2-UPLOADING，3-COMPLETING，4-AVAILABLE，5-DELETED，6-EXPIRED，7-ABORTED，8-FAILED。
     */
    private Integer status;

    private LocalDateTime deleteTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
