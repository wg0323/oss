package com.osplatform.platform.quota.entity;

import lombok.Data;

/**
 * 配额超限判定结果（失败路径二次判定用）。
 *
 * @author os-platform
 */
@Data
public class QuotaLimitCheck {

    private Boolean bytesExceeded;

    private Boolean filesExceeded;
}
