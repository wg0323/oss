package com.osplatform.platform.reconcile.constant;

/**
 * 对账处置动作。
 *
 * @author os-platform
 */
public final class ReconcileHandleAction {

    public static final String DELETE_ORPHAN = "DELETE_ORPHAN";

    public static final String IGNORE = "IGNORE";

    public static final String MARK_ABNORMAL = "MARK_ABNORMAL";

    public static final String ABORT_SESSION = "ABORT_SESSION";

    private ReconcileHandleAction() {
    }
}
