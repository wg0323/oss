package com.osplatform.platform.reconcile.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.osplatform.platform.reconcile.entity.OsReconcileItem;
import com.osplatform.platform.reconcile.entity.ReconcileStat;

import java.time.LocalDate;
import java.util.List;

/**
 * 对账条目 Service。
 *
 * @author os-platform
 */
public interface ReconcileItemService extends IService<OsReconcileItem> {

    /**
     * 按文件查全部对账条目（文件详情用），时间倒序。
     *
     * @param fileId 文件ID
     * @return 条目列表
     */
    List<OsReconcileItem> listByFileId(String fileId);

    /**
     * 按日期统计各类型与状态数量。
     *
     * @param taskDate 对账日期
     * @return 统计行
     */
    List<ReconcileStat> countByTypeAndStatus(LocalDate taskDate);
}
