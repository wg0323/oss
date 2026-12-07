package com.osplatform.platform.framework.infra.id;

import java.security.SecureRandom;

/**
 * UUIDv7 生成器（RFC 9562）：48 位毫秒时间戳 + 74 位随机，36 位小写，时间有序且不可枚举。
 *
 * @author os-platform
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final int BYTE_LENGTH = 16;

    private static final int TIMESTAMP_BYTES = 6;

    private static final int RANDOM_BYTES = 10;

    private static final int VERSION_7_NIBBLE = 0x70;

    private static final int VARIANT_RFC_BITS = 0x80;

    private static final int[] DASH_POSITIONS = {4, 6, 8, 10};

    private UuidV7() {
    }

    public static String generate() {
        byte[] bytes = new byte[BYTE_LENGTH];
        long timestamp = System.currentTimeMillis();
        for (int i = TIMESTAMP_BYTES - 1; i >= 0; i--) {
            bytes[i] = (byte) (timestamp & 0xFF);
            timestamp >>>= 8;
        }
        byte[] random = new byte[RANDOM_BYTES];
        RANDOM.nextBytes(random);
        System.arraycopy(random, 0, bytes, TIMESTAMP_BYTES, RANDOM_BYTES);
        bytes[6] = (byte) ((bytes[6] & 0x0F) | VERSION_7_NIBBLE);
        bytes[8] = (byte) ((bytes[8] & 0x3F) | VARIANT_RFC_BITS);
        return format(bytes);
    }

    private static String format(byte[] bytes) {
        StringBuilder uuid = new StringBuilder(36);
        int dashIndex = 0;
        for (int i = 0; i < bytes.length; i++) {
            if (dashIndex < DASH_POSITIONS.length && i == DASH_POSITIONS[dashIndex]) {
                uuid.append('-');
                dashIndex++;
            }
            uuid.append(Character.forDigit((bytes[i] >> 4) & 0xF, 16))
                    .append(Character.forDigit(bytes[i] & 0xF, 16));
        }
        return uuid.toString();
    }
}
