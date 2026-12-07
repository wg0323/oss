package com.osplatform.platform.reconcile.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 对账报告条目。
 *
 * @author os-platform
 */
@Data
@TableName("os_reconcile_item")
public class OsReconcileItem {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private LocalDate taskDate;

    /**
     * 1-孤儿对象，2-幽灵记录，3-内容不一致，4-无主会话，5-COMPLETING卡死，6-引用计数异常。
     */
    private Integer itemType;

    /**
     * 去重键：对象类用 objectKey，记录类用 fileId。
     */
    private String itemKey;

    private Long appId;

    private String fileId;

    private String objectKey;

    /**
     * 明细 JSON 字符串。
     */
    private String detail;

    /**
     * 1-待处理，2-已忽略，3-已处置。
     */
    private Integer status;

    private Long handleUserId;

    private LocalDateTime handleTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
