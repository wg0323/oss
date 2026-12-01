package com.osplatform.client.internal;

/**
 * 查询参数键值对，签名时按名称与值 ASCII 升序规范化。
 *
 * @author os-platform
 */
public final class QueryParam {

    private final String name;

    private final String value;

    public QueryParam(String name, String value) {
        this.name = name;
        this.value = value;
    }

    public String getName() {
        return name;
    }

    public String getValue() {
        return value;
    }

    @Override
    public String toString() {
        return name + "=" + value;
    }
}
