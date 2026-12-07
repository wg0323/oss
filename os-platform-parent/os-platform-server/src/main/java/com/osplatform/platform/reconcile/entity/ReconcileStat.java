package com.osplatform.platform.reconcile.entity;

import lombok.Data;

/**
 * 对账条目按类型与状态的统计行。
 *
 * @author os-platform
 */
@Data
public class ReconcileStat {

    private Integer itemType;

    private Integer status;

    private Integer total;
}
