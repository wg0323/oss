package com.osplatform.platform.framework.idempotent.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.framework.idempotent.IdempotencyProperties;
import com.osplatform.platform.framework.idempotent.IdempotencyResult;
import com.osplatform.platform.framework.idempotent.IdempotencyState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 幂等键 Redis 实现的容器测试：首次、重放、指纹不符、处理中、释放与 executionId 防护。
 *
 * @author os-platform
 */
@Testcontainers(disabledWithoutDocker = true)
class IdempotencyKeyServiceTest {

    private static final String SCOPE = "AppController.create";

    private static final String USER = "1";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.0.14"))
            .withExposedPorts(6379)
            .waitingFor(Wait.forListeningPort());

    private static RedissonClient redissonClient;

    private IdempotencyProperties properties;

    private IdempotencyKeyServiceImpl service;

    @BeforeAll
    static void initClient() {
        Config config = new Config();
        config.useSingleServer()
                .setAddress("redis://" + REDIS.getHost() + ":" + REDIS.getMappedPort(6379));
        redissonClient = Redisson.create(config);
    }

    @AfterAll
    static void shutdownClient() {
        if (redissonClient != null) {
            redissonClient.shutdown();
        }
    }

    @BeforeEach
    void setUp() {
        properties = new IdempotencyProperties();
        properties.setMaxResultBytes(64);
        service = new IdempotencyKeyServiceImpl(redissonClient, new ObjectMapper(), properties);
    }

    @Test
    void completeThenDuplicateAndMismatch() {
        String key = newKey();

        IdempotencyResult first = service.acquire(SCOPE, USER, key, "fp-1");
        assertThat(first.getState()).isEqualTo(IdempotencyState.FIRST_TIME);

        service.complete(SCOPE, USER, key, "fp-1", first.getExecutionId(), "{\"ok\":true}");

        IdempotencyResult replay = service.acquire(SCOPE, USER, key, "fp-1");
        assertThat(replay.getState()).isEqualTo(IdempotencyState.DUPLICATE);
        assertThat(replay.getResultJson()).isEqualTo("{\"ok\":true}");

        IdempotencyResult mismatch = service.acquire(SCOPE, USER, key, "fp-2");
        assertThat(mismatch.getState()).isEqualTo(IdempotencyState.PAYLOAD_MISMATCH);
    }

    @Test
    void inProgressRejectsConcurrentAcquire() {
        String key = newKey();
        service.acquire(SCOPE, USER, key, "fp-1");

        assertThat(service.acquire(SCOPE, USER, key, "fp-1").getState())
                .isEqualTo(IdempotencyState.CONFLICT);
    }

    @Test
    void releaseAllowsRetry() {
        String key = newKey();
        IdempotencyResult first = service.acquire(SCOPE, USER, key, "fp-1");

        service.release(SCOPE, USER, key, "fp-1", first.getExecutionId());

        assertThat(service.acquire(SCOPE, USER, key, "fp-1").getState())
                .isEqualTo(IdempotencyState.FIRST_TIME);
    }

    @Test
    void wrongExecutionIdCannotCompleteOrRelease() {
        String key = newKey();
        IdempotencyResult first = service.acquire(SCOPE, USER, key, "fp-1");

        service.complete(SCOPE, USER, key, "fp-1", "wrong-execution", "{\"ok\":true}");
        service.release(SCOPE, USER, key, "fp-1", "wrong-execution");
        assertThat(service.acquire(SCOPE, USER, key, "fp-1").getState())
                .isEqualTo(IdempotencyState.CONFLICT);

        service.complete(SCOPE, USER, key, "fp-1", first.getExecutionId(), "{\"ok\":true}");
        assertThat(service.acquire(SCOPE, USER, key, "fp-1").getState())
                .isEqualTo(IdempotencyState.DUPLICATE);
    }

    @Test
    void oversizedResultIsNotCached() {
        properties.setMaxResultBytes(5);
        String key = newKey();
        IdempotencyResult first = service.acquire(SCOPE, USER, key, "fp-1");

        service.complete(SCOPE, USER, key, "fp-1", first.getExecutionId(), "123456");

        assertThat(service.acquire(SCOPE, USER, key, "fp-1").getState())
                .isEqualTo(IdempotencyState.RESULT_TOO_LARGE);
    }

    private String newKey() {
        return "k-" + UUID.randomUUID();
    }
}
