package com.osplatform.platform.file.constant;

/**
 * 文件状态码，取值与 os_file.status 字段注释一致。
 *
 * @author os-platform
 */
public final class FileStatus {

    public static final int PENDING = 1;

    public static final int UPLOADING = 2;

    public static final int COMPLETING = 3;

    public static final int AVAILABLE = 4;

    public static final int DELETED = 5;

    public static final int EXPIRED = 6;

    public static final int ABORTED = 7;

    public static final int FAILED = 8;

    private FileStatus() {
    }
}
