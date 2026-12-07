package com.osplatform.platform.reconcile.constant;

/**
 * 对账条目类型，取值与 os_reconcile_item.item_type 字段注释一致。
 *
 * @author os-platform
 */
public final class ReconcileItemType {

    public static final int ORPHAN_OBJECT = 1;

    public static final int GHOST_FILE = 2;

    public static final int CONTENT_MISMATCH = 3;

    public static final int ORPHAN_SESSION = 4;

    public static final int STUCK_COMPLETING = 5;

    public static final int REF_COUNT_ABNORMAL = 6;

    private ReconcileItemType() {
    }
}
