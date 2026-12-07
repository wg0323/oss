package com.osplatform.platform.framework.infra.crypto;

import com.osplatform.platform.framework.config.OsProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * appSecret 的 AES-GCM 加解密，密文格式 v1:base64(iv+ciphertext)。
 *
 * @author os-platform
 */
@Slf4j
@Component
public class AesGcmCipher {

    private static final String PREFIX = "v1:";

    private static final int IV_LENGTH = 12;

    private static final int TAG_LENGTH_BITS = 128;

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private final SecureRandom secureRandom = new SecureRandom();

    private final OsProperties properties;

    private volatile SecretKeySpec key;

    public AesGcmCipher(OsProperties properties) {
        this.properties = properties;
    }

    public String encrypt(String plainText) {
        SecretKeySpec secretKey = secretKey();
        try {
            byte[] iv = new byte[IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] payload = ByteBuffer.allocate(iv.length + cipherText.length).put(iv).put(cipherText).array();
            return PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("appSecret 加密失败", ex);
        }
    }

    public String decrypt(String cipherText) {
        if (cipherText == null || !cipherText.startsWith(PREFIX)) {
            throw new IllegalStateException("不支持的密文格式");
        }
        SecretKeySpec secretKey = secretKey();
        try {
            byte[] payload = Base64.getDecoder().decode(cipherText.substring(PREFIX.length()));
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] plain = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            log.error("appSecret 解密失败", ex);
            throw new IllegalStateException("appSecret 解密失败，请检查 OS_MASTER_KEY");
        }
    }

    private SecretKeySpec secretKey() {
        SecretKeySpec current = key;
        if (current == null) {
            synchronized (this) {
                current = key;
                if (current == null) {
                    current = loadKey();
                    key = current;
                }
            }
        }
        return current;
    }

    private SecretKeySpec loadKey() {
        String masterKey = properties.getMasterKey();
        if (masterKey == null || masterKey.isBlank()) {
            throw new IllegalStateException("缺少 OS_MASTER_KEY（Base64 32 字节）");
        }
        byte[] raw = Base64.getDecoder().decode(masterKey);
        if (raw.length != 32) {
            throw new IllegalStateException("OS_MASTER_KEY 解码后必须是 32 字节");
        }
        return new SecretKeySpec(raw, "AES");
    }
}
