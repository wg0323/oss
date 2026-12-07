package com.osplatform.platform.framework.infra.crypto;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * OpenAPI HMAC 签名：stringToSign、规范化查询串与常量时间比较。
 *
 * <pre>
 * stringToSign = Method + "\n" + Path + "\n" + CanonicalQuery + "\n"
 *              + Timestamp + "\n" + Nonce + "\n" + lowerHex(SHA256(rawBody))
 * X-Sign = lowerHex(HMAC-SHA256(appSecret, stringToSign))
 * </pre>
 *
 * @author os-platform
 */
public final class HmacSigner {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private HmacSigner() {
    }

    public static String stringToSign(String method, String path, String canonicalQuery,
                                      String timestamp, String nonce, String bodySha256Hex) {
        return method + "\n" + path + "\n" + canonicalQuery + "\n" + timestamp + "\n" + nonce + "\n" + bodySha256Hex;
    }

    /**
     * 查询参数按名称 ASCII 升序、RFC 3986 编码后以 &amp; 连接；无参数返回空串。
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
            pairs.add(new String[]{encode(decode(name)), encode(decode(value))});
        }
        pairs.sort(Comparator.comparing((String[] pair) -> pair[0]).thenComparing(pair -> pair[1]));
        return pairs.stream().map(pair -> pair[0] + "=" + pair[1]).collect(Collectors.joining("&"));
    }

    public static String sha256Hex(byte[] data) {
        try {
            return toHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 不支持 SHA-256", ex);
        }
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

    public static boolean verify(String secret, String stringToSign, String signature) {
        if (signature == null || signature.isEmpty()) {
            return false;
        }
        byte[] expected = sign(secret, stringToSign).getBytes(StandardCharsets.UTF_8);
        byte[] actual = signature.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    private static String encode(String value) {
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private static String decode(String value) {
        try {
            return java.net.URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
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
