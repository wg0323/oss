package com.osplatform.client;

/**
 * 文件可见性取值，与平台 POST 请求体中的 visibility 字段一致。
 *
 * <p>{@link #PUBLIC} 的对象上传到公开桶，平台返回永久直链，可直接用作
 * img/video 标签的 src；{@link #PRIVATE} 为缺省值，只能通过预签名 URL 短时访问。</p>
 *
 * @author os-platform
 */
public final class Visibility {

    public static final String PRIVATE = "private";

    public static final String PUBLIC = "public";

    private Visibility() {
    }
}
