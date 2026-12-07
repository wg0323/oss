package com.osplatform.platform.framework.infra.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * HMAC 签名向量与规范化查询串。
 *
 * @author os-platform
 */
class HmacSignerTest {

    private static final String SECRET = "test-secret";

    @Test
    void stringToSignMatchesKnownVector() {
        String bodyHash = HmacSigner.sha256Hex("{\"fileName\":\"a.txt\"}".getBytes(StandardCharsets.UTF_8));
        String stringToSign = HmacSigner.stringToSign("POST", "/openapi/v1/files/presign-upload", "",
                "1700000000000", "abcdef1234567890", bodyHash);

        assertThat(bodyHash).isEqualTo("327df01fc8229bfd259afaf3d085615b66bf4e1cd296d640407ba8530ace9f9e");
        assertThat(stringToSign).isEqualTo("POST\n/openapi/v1/files/presign-upload\n\n1700000000000\n"
                + "abcdef1234567890\n327df01fc8229bfd259afaf3d085615b66bf4e1cd296d640407ba8530ace9f9e");
    }

    @Test
    void signatureMatchesKnownVector() {
        String bodyHash = HmacSigner.sha256Hex("{\"fileName\":\"a.txt\"}".getBytes(StandardCharsets.UTF_8));
        String stringToSign = HmacSigner.stringToSign("POST", "/openapi/v1/files/presign-upload", "",
                "1700000000000", "abcdef1234567890", bodyHash);

        assertThat(HmacSigner.sign(SECRET, stringToSign))
                .isEqualTo("a032dda541c4c588260bf7367d732f0ecba7777b8faaa047c3ff9e1ba4262ade");
        assertThat(HmacSigner.verify(SECRET, stringToSign,
                "a032dda541c4c588260bf7367d732f0ecba7777b8faaa047c3ff9e1ba4262ade")).isTrue();
        assertThat(HmacSigner.verify(SECRET, stringToSign,
                "A032DDA541C4C588260BF7367D732F0ECBA7777B8FAAA047C3FF9E1BA4262ADE")).isTrue();
    }

    @Test
    void canonicalQuerySortsByName() {
        assertThat(HmacSigner.canonicalQuery("b=2&a=1&a=3")).isEqualTo("a=1&a=3&b=2");
        assertThat(HmacSigner.canonicalQuery("x=a%20b&name=%E4%B8%AD%E6%96%87"))
                .isEqualTo("name=%E4%B8%AD%E6%96%87&x=a%20b");
        assertThat(HmacSigner.canonicalQuery(null)).isEmpty();
        assertThat(HmacSigner.canonicalQuery("")).isEmpty();
    }

    @Test
    void shorthandVerifyRejectsWrongSignature() {
        assertThat(HmacSigner.verify(SECRET, "payload", "deadbeef")).isFalse();
        assertThat(HmacSigner.verify(SECRET, "payload", null)).isFalse();
    }
}
