package com.osplatform.platform.audit.constant;

/**
 * 审计动作码，取值与 os_audit_log.action 字段注释一致。
 *
 * @author os-platform
 */
public final class AuditAction {

    public static final String PRESIGN_UPLOAD = "PRESIGN_UPLOAD";

    public static final String CONFIRM = "CONFIRM";

    public static final String INSTANT_HIT = "INSTANT_HIT";

    public static final String MULTIPART_INIT = "MULTIPART_INIT";

    public static final String PARTS_PRESIGN = "PARTS_PRESIGN";

    public static final String COMPLETE = "COMPLETE";

    public static final String ABORT = "ABORT";

    public static final String DOWNLOAD_URL = "DOWNLOAD_URL";

    public static final String BATCH_DOWNLOAD_URL = "BATCH_DOWNLOAD_URL";

    public static final String DELETE = "DELETE";

    public static final String RESTORE = "RESTORE";

    public static final String ADMIN_APP_CREATE = "ADMIN_APP_CREATE";

    public static final String ADMIN_APP_UPDATE = "ADMIN_APP_UPDATE";

    public static final String ADMIN_SECRET_RESET = "ADMIN_SECRET_RESET";

    public static final String ADMIN_SESSION_ABORT = "ADMIN_SESSION_ABORT";

    public static final String ADMIN_RECONCILE_HANDLE = "ADMIN_RECONCILE_HANDLE";

    private AuditAction() {
    }
}
