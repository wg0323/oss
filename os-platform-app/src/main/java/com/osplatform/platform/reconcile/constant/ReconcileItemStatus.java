package com.osplatform.platform.reconcile.constant;

/**
 * 对账条目状态，取值与 os_reconcile_item.status 字段注释一致。
 *
 * @author os-platform
 */
public final class ReconcileItemStatus {

    public static final int PENDING = 1;

    public static final int IGNORED = 2;

    public static final int HANDLED = 3;

    private ReconcileItemStatus() {
    }
}
