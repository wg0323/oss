package com.osplatform.client;

import com.osplatform.client.support.FakePlatformServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;

/**
 * SDK 测试基类：伪平台与客户端生命周期、临时文件与摘要工具。
 *
 * @author os-platform
 */
abstract class AbstractOsClientTest {

    protected FakePlatformServer server;

    protected OsClient client;

    @TempDir
    protected Path tempDir;

    @BeforeEach
    void setUp() {
        server = new FakePlatformServer();
        client = newClient(FakePlatformServer.APP_SECRET);
    }

    @AfterEach
    void tearDown() {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }
    }

    protected OsClient newClient(String appSecret) {
        return OsClient.builder()
                .endpoint(server.endpoint())
                .appKey(FakePlatformServer.APP_KEY)
                .appSecret(appSecret)
                .build();
    }

    protected Path writeFile(String name, byte[] content) throws IOException {
        Path file = tempDir.resolve(name);
        Files.write(file, content);
        return file;
    }

    protected static byte[] patternBytes(int size, int seed) {
        byte[] content = new byte[size];
        for (int index = 0; index < size; index++) {
            content[index] = (byte) ((index + seed) % 251);
        }
        return content;
    }

    protected static String sha256Hex(byte[] content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
            StringBuilder builder = new StringBuilder(digest.length * 2);
            for (byte value : digest) {
                builder.append(Character.forDigit((value >> 4) & 0xF, 16))
                        .append(Character.forDigit(value & 0xF, 16));
            }
            return builder.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
