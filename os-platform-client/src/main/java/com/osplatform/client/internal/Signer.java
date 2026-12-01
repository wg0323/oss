package com.osplatform.client.internal;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * OpenAPI 签名：stringToSign、规范化查询串、随机 nonce 与幂等键。
 *
 * <pre>
 * stringToSign = Method + "\n" + Path + "\n" + CanonicalQuery + "\n"
 *              + Timestamp + "\n" + Nonce + "\n" + lowerHex(SHA256(rawBody))
 * X-Sign = lowerHex(HMAC-SHA256(appSecret, stringToSign))
 * </pre>
 *
 * @author os-platform
 */
public final class Signer {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private static final String SHA_256 = "SHA-256";

    private Signer() {
    }

    public static String stringToSign(String method, String path, String canonicalQuery,
                                      String timestamp, String nonce, String bodySha256Hex) {
        return method + "\n" + path + "\n" + canonicalQuery + "\n" + timestamp + "\n" + nonce + "\n" + bodySha256Hex;
    }

    /**
     * 查询参数按名称 ASCII 升序、RFC 3986 编码后以 &amp; 连接；无参数返回空串。
     */
    public static String canonicalQuery(List<QueryParam> params) {
        if (params == null || params.isEmpty()) {
            return "";
        }
        List<String[]> pairs = new ArrayList<>(params.size());
        for (QueryParam param : params) {
            pairs.add(new String[]{param.getName(), param.getValue()});
        }
        return canonicalPairs(pairs);
    }

    /**
     * 按平台规则规范化原始查询串，供测试与排障复用。
     */
    public static String canonicalQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return "";
        }
        List<String[]> pairs = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int separator = pair.indexOf('=');
            String name = separator < 0 ? pair : pair.substring(0, separator);
            String value = separator < 0 ? "" : pair.substring(separator + 1);
            pairs.add(new String[]{decode(name), decode(value)});
        }
        return canonicalPairs(pairs);
    }

    public static String sign(String secret, String stringToSign) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            return toHex(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("HMAC 签名失败", ex);
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            return toHex(MessageDigest.getInstance(SHA_256).digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 不支持 SHA-256", ex);
        }
    }

    public static String randomNonce() {
        return UUID.randomUUID().toString();
    }

    /**
     * requestId 仅允许 [A-Za-z0-9-]，UUID 字符串满足要求。
     */
    public static String randomRequestId() {
        return UUID.randomUUID().toString();
    }

    /**
     * 幂等键仅允许 [A-Za-z0-9_-]，取 UUID 去横线后的 32 位十六进制。
     */
    public static String randomIdempotencyKey() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static String encode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
                    .replace("+", "%20")
                    .replace("*", "%2A")
                    .replace("%7E", "~");
        } catch (UnsupportedEncodingException ex) {
            throw new IllegalStateException("JVM 不支持 UTF-8", ex);
        }
    }

    private static String canonicalPairs(List<String[]> pairs) {
        List<String[]> encoded = new ArrayList<>(pairs.size());
        for (String[] pair : pairs) {
            encoded.add(new String[]{encode(pair[0]), encode(pair[1])});
        }
        Collections.sort(encoded, new Comparator<String[]>() {
            @Override
            public int compare(String[] left, String[] right) {
                int byName = left[0].compareTo(right[0]);
                return byName != 0 ? byName : left[1].compareTo(right[1]);
            }
        });
        StringBuilder builder = new StringBuilder();
        for (String[] pair : encoded) {
            if (builder.length() > 0) {
                builder.append('&');
            }
            builder.append(pair[0]).append('=').append(pair[1]);
        }
        return builder.toString();
    }

    private static String decode(String value) {
        try {
            return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8.name());
        } catch (Exception ex) {
            return value;
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            hex.append(HEX[(value >> 4) & 0xF]).append(HEX[value & 0xF]);
        }
        return hex.toString();
    }
}
