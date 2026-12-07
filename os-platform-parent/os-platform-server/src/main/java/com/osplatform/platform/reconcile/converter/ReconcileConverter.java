package com.osplatform.platform.reconcile.converter;

import com.osplatform.platform.reconcile.constant.ReconcileItemStatus;
import com.osplatform.platform.reconcile.constant.ReconcileItemType;
import com.osplatform.platform.reconcile.entity.OsReconcileItem;
import com.osplatform.platform.reconcile.vo.ReconcileItemVO;

/**
 * 对账条目实体到 VO 的转换（类型与状态转文案）。
 *
 * @author os-platform
 */
public final class ReconcileConverter {

    private static final String UNKNOWN = "UNKNOWN";

    private ReconcileConverter() {
    }

    public static ReconcileItemVO toVO(OsReconcileItem item) {
        ReconcileItemVO vo = new ReconcileItemVO();
        vo.setId(item.getId());
        vo.setTaskDate(item.getTaskDate());
        vo.setItemType(item.getItemType());
        vo.setItemTypeText(typeText(item.getItemType()));
        vo.setItemKey(item.getItemKey());
        vo.setAppId(item.getAppId());
        vo.setFileId(item.getFileId());
        vo.setObjectKey(item.getObjectKey());
        vo.setDetail(item.getDetail());
        vo.setStatus(item.getStatus());
        vo.setStatusText(statusText(item.getStatus()));
        vo.setHandleUserId(item.getHandleUserId());
        vo.setHandleTime(item.getHandleTime());
        vo.setCreateTime(item.getCreateTime());
        return vo;
    }

    private static String typeText(Integer itemType) {
        if (itemType == null) {
            return UNKNOWN;
        }
        switch (itemType) {
            case ReconcileItemType.ORPHAN_OBJECT:
                return "孤儿对象";
            case ReconcileItemType.GHOST_FILE:
                return "幽灵记录";
            case ReconcileItemType.CONTENT_MISMATCH:
                return "内容不一致";
            case ReconcileItemType.ORPHAN_SESSION:
                return "无主会话";
            case ReconcileItemType.STUCK_COMPLETING:
                return "COMPLETING卡死";
            case ReconcileItemType.REF_COUNT_ABNORMAL:
                return "引用计数异常";
            default:
                return UNKNOWN;
        }
    }

    private static String statusText(Integer status) {
        if (status == null) {
            return UNKNOWN;
        }
        switch (status) {
            case ReconcileItemStatus.PENDING:
                return "待处理";
            case ReconcileItemStatus.IGNORED:
                return "已忽略";
            case ReconcileItemStatus.HANDLED:
                return "已处置";
            default:
                return UNKNOWN;
        }
    }
}
