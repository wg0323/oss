package com.osplatform.platform.reconcile.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.osplatform.platform.reconcile.entity.OsReconcileItem;
import com.osplatform.platform.reconcile.entity.ReconcileStat;
import com.osplatform.platform.reconcile.mapper.ReconcileItemMapper;
import com.osplatform.platform.reconcile.service.ReconcileItemService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * 对账条目 Service 实现。
 *
 * @author os-platform
 */
@Service
public class ReconcileItemServiceImpl extends ServiceImpl<ReconcileItemMapper, OsReconcileItem>
        implements ReconcileItemService {

    @Override
    public List<OsReconcileItem> listByFileId(String fileId) {
        return lambdaQuery()
                .eq(OsReconcileItem::getFileId, fileId)
                .orderByDesc(OsReconcileItem::getCreateTime)
                .list();
    }

    @Override
    public List<ReconcileStat> countByTypeAndStatus(LocalDate taskDate) {
        return baseMapper.countByTypeAndStatus(taskDate);
    }
}
