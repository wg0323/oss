package com.osplatform.platform.file.constant;

/**
 * 文件可见性，取值与 os_file.visibility 字段注释一致。
 *
 * <p>私有文件走预签名短时 URL；公开文件落在公开桶，对外暴露永久直链。
 * API 层对外使用小写文本 {@code private}/{@code public}。</p>
 *
 * @author os-platform
 */
public final class FileVisibility {

    public static final int PRIVATE = 0;

    public static final int PUBLIC = 1;

    private static final String TEXT_PUBLIC = "public";

    private static final String TEXT_PRIVATE = "private";

    private FileVisibility() {
    }

    /**
     * 解析 API 文本，缺省（null）按私有处理。
     */
    public static int parse(String text) {
        return TEXT_PUBLIC.equals(text) ? PUBLIC : PRIVATE;
    }

    public static String text(Integer visibility) {
        return Integer.valueOf(PUBLIC).equals(visibility) ? TEXT_PUBLIC : TEXT_PRIVATE;
    }

    public static boolean isPublic(Integer visibility) {
        return Integer.valueOf(PUBLIC).equals(visibility);
    }

    /**
     * 归一化：除公开外的任何取值（含 null）都按私有处理。
     */
    public static int normalize(Integer visibility) {
        return isPublic(visibility) ? PUBLIC : PRIVATE;
    }
}
