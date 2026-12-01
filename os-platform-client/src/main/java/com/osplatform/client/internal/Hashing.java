package com.osplatform.client.internal;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 流式摘要工具：整文件 SHA-256、字节数组摘要。
 *
 * @author os-platform
 */
final class Hashing {

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final int BUFFER_SIZE = 8192;

    private Hashing() {
    }

    static String sha256Hex(Path file) throws IOException {
        MessageDigest digest = newDigest();
        InputStream input = Files.newInputStream(file);
        try {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        } finally {
            input.close();
        }
        return toHex(digest.digest());
    }

    static String sha256Hex(InputStream input) throws IOException {
        MessageDigest digest = newDigest();
        byte[] buffer = new byte[BUFFER_SIZE];
        int read;
        while ((read = input.read(buffer)) != -1) {
            digest.update(buffer, 0, read);
        }
        return toHex(digest.digest());
    }

    static byte[] sha256(byte[] data) {
        return newDigest().digest(data);
    }

    static String base64(byte[] data) {
        return java.util.Base64.getEncoder().encodeToString(data);
    }

    static String toHex(byte[] bytes) {
        StringBuilder hex = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            hex.append(HEX[(value >> 4) & 0xF]).append(HEX[value & 0xF]);
        }
        return hex.toString();
    }

    private static MessageDigest newDigest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JVM 不支持 SHA-256", ex);
        }
    }
}
