package com.osplatform.client;

/**
 * 下载 URL 的 Content-Disposition 取值。
 *
 * @author os-platform
 */
public enum Disposition {

    INLINE("inline"),

    ATTACHMENT("attachment");

    private final String value;

    Disposition(String value) {
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
