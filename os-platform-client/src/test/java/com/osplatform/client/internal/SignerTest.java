package com.osplatform.client.internal;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 签名已知向量、规范化查询串、幂等键与摘要格式。
 *
 * @author os-platform
 */
class SignerTest {

    private static final String SECRET = "test-secret";

    @Test
    void signatureMatchesPlatformKnownVector() {
        byte[] body = "{\"fileName\":\"a.txt\"}".getBytes(StandardCharsets.UTF_8);
        String bodyHash = Signer.sha256Hex(body);
        String stringToSign = Signer.stringToSign("POST", "/openapi/v1/files/presign-upload", "",
                "1700000000000", "abcdef1234567890", bodyHash);

        assertEquals("327df01fc8229bfd259afaf3d085615b66bf4e1cd296d640407ba8530ace9f9e", bodyHash);
        assertEquals("POST\n/openapi/v1/files/presign-upload\n\n1700000000000\n"
                + "abcdef1234567890\n327df01fc8229bfd259afaf3d085615b66bf4e1cd296d640407ba8530ace9f9e",
                stringToSign);
        assertEquals("a032dda541c4c588260bf7367d732f0ecba7777b8faaa047c3ff9e1ba4262ade",
                Signer.sign(SECRET, stringToSign));
    }

    @Test
    void canonicalQuerySortsByNameAndValue() {
        assertEquals("a=1&a=3&b=2", Signer.canonicalQuery("b=2&a=1&a=3"));
        assertEquals("name=%E4%B8%AD%E6%96%87&x=a%20b",
                Signer.canonicalQuery("x=a%20b&name=%E4%B8%AD%E6%96%87"));
        assertEquals("", Signer.canonicalQuery((String) null));
        assertEquals("", Signer.canonicalQuery(""));

        List<QueryParam> params = new ArrayList<>();
        params.add(new QueryParam("expires", "300"));
        params.add(new QueryParam("disposition", "inline"));
        assertEquals("disposition=inline&expires=300", Signer.canonicalQuery(params));
    }

    @Test
    void emptyBodyDigestMatchesRfc9530Format() {
        String base64 = Hashing.base64(Hashing.sha256(new byte[0]));
        assertEquals("47DEQpj8HBSa+/TImW+5JCeuQeRkm5NMpJWZG3hSuFU=", base64);
    }

    @Test
    void generatedKeysSatisfyPlatformPatterns() {
        String idempotencyKey = Signer.randomIdempotencyKey();
        assertTrue(idempotencyKey.matches("^[A-Za-z0-9_-]{8,128}$"));
        assertEquals(32, idempotencyKey.length());

        String requestId = Signer.randomRequestId();
        assertTrue(requestId.matches("^[A-Za-z0-9-]{1,64}$"));

        String nonce = Signer.randomNonce();
        assertTrue(nonce.matches("^[A-Za-z0-9-]{16,64}$"));
    }

    @Test
    void pathSegmentEncodingFollowsRfc3986() {
        assertEquals("a%20b", Signer.encode("a b"));
        assertEquals("%E4%B8%AD%E6%96%87", Signer.encode("中文"));
    }
}
