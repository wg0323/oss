package com.osplatform.platform.upload.constant;

/**
 * 上传会话状态码，取值与 os_upload_session.status 字段注释一致。
 *
 * @author os-platform
 */
public final class SessionStatus {

    public static final int ACTIVE = 1;

    public static final int COMPLETED = 2;

    public static final int ABORTED = 3;

    public static final int EXPIRED = 4;

    private SessionStatus() {
    }
}
