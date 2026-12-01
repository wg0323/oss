package com.osplatform.platform.quota.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.quota.entity.OsQuotaUsage;
import com.osplatform.platform.quota.vo.QuotaOverviewVO;

import java.util.List;

/**
 * 配额 Service，预占/转正/释放方法在 M4 补入。
 *
 * @author os-platform
 */
public interface QuotaService extends IService<OsQuotaUsage> {

    /**
     * 应用创建时初始化配额行（用量全 0）。
     *
     * @param appId 应用ID
     */
    void initQuota(Long appId);

    /**
     * 按应用查配额用量，应用无配额行时返回 null。
     *
     * @param appId 应用ID
     * @return 配额用量
     */
    OsQuotaUsage getByAppId(Long appId);

    /**
     * 预占配额，超限时抛 42901/42902；并发预占不会超卖（单条原子 UPDATE）。
     *
     * @param appId 应用ID
     * @param bytes 容量（字节）
     * @param files 文件数
     */
    void reserve(Long appId, long bytes, long files);

    /**
     * 直接占用配额（秒传等无预占场景），超限时抛 42901/42902。
     *
     * @param appId 应用ID
     * @param bytes 容量（字节）
     * @param files 文件数
     */
    void occupyDirect(Long appId, long bytes, long files);

    /**
     * 预占转正式占用；预占不足说明状态不一致，抛内部错误。
     *
     * @param appId 应用ID
     * @param bytes 容量（字节）
     * @param files 文件数
     */
    void convertReserved(Long appId, long bytes, long files);

    /**
     * 释放预占（abort/expire 等）；预占不足时仅记录告警，不中断（详见设计 §4.6）。
     *
     * @param appId 应用ID
     * @param bytes 容量（字节）
     * @param files 文件数
     */
    void releaseReserved(Long appId, long bytes, long files);

    /**
     * 释放正式占用（软删时调用）；占用不足时仅记录告警，不中断（详见设计 §4.6）。
     *
     * @param appId 应用ID
     * @param bytes 容量（字节）
     * @param files 文件数
     */
    void releaseUsed(Long appId, long bytes, long files);

    /**
     * 每日校准：按 AVAILABLE 文件重算正式占用，按 PENDING/UPLOADING 重算预占。
     *
     * @param appId 应用ID
     */
    void recalibrate(Long appId);

    /**
     * 配额看板：全部应用与用量。
     *
     * @return 看板行列表
     */
    List<QuotaOverviewVO> overview();
}
