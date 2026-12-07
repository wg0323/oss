package com.osplatform.platform.framework.infra.crypto;

import com.osplatform.platform.framework.config.OsProperties;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * AES-GCM 加解密。
 *
 * @author os-platform
 */
class AesGcmCipherTest {

    private static final String MASTER_KEY =
            Base64.getEncoder().encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Test
    void encryptAndDecryptRoundTrip() {
        AesGcmCipher cipher = cipherWithKey(MASTER_KEY);

        String encrypted = cipher.encrypt("sk_live_123456");

        assertThat(encrypted).startsWith("v1:");
        assertThat(cipher.decrypt(encrypted)).isEqualTo("sk_live_123456");
        assertThat(cipher.encrypt("sk_live_123456")).isNotEqualTo(encrypted);
    }

    @Test
    void missingMasterKeyFailsOnUse() {
        AesGcmCipher cipher = cipherWithKey(null);

        assertThatThrownBy(() -> cipher.encrypt("plain"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OS_MASTER_KEY");
    }

    @Test
    void decryptRejectsTamperedCipherText() {
        AesGcmCipher cipher = cipherWithKey(MASTER_KEY);
        String encrypted = cipher.encrypt("sk_live_123456");
        String tampered = encrypted.substring(0, encrypted.length() - 4) + "AAAA";

        assertThatThrownBy(() -> cipher.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    private AesGcmCipher cipherWithKey(String masterKey) {
        OsProperties properties = new OsProperties();
        properties.setMasterKey(masterKey);
        return new AesGcmCipher(properties);
    }
}
