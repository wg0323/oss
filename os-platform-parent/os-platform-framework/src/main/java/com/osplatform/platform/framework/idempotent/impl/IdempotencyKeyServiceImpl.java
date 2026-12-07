package com.osplatform.platform.framework.idempotent.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.osplatform.platform.framework.idempotent.IdempotencyKeyService;
import com.osplatform.platform.framework.idempotent.IdempotencyProperties;
import com.osplatform.platform.framework.idempotent.IdempotencyResult;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBucket;
import org.redisson.api.RScript;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 幂等键 Redis 实现：StringCodec + SET NX PX + Lua 原子完成/释放。
 *
 * @author os-platform
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IdempotencyKeyServiceImpl implements IdempotencyKeyService {

    private static final String KEY_PREFIX = "os:idem:";

    private static final String IN_PROGRESS = "INPROGRESS";

    private static final String COMPLETED = "COMPLETED";

    private static final String COMPLETE_LUA =
            "local v = redis.call('GET', KEYS[1]) "
                    + "if not v then return 0 end "
                    + "local ok, o = pcall(cjson.decode, v) "
                    + "if not ok or type(o) ~= 'table' or o.status ~= 'INPROGRESS' then return 0 end "
                    + "if o.fingerprint ~= ARGV[1] or o.executionId ~= ARGV[2] then return -1 end "
                    + "o.status = 'COMPLETED' "
                    + "if ARGV[3] ~= '' then o.result = ARGV[3] end "
                    + "redis.call('SET', KEYS[1], cjson.encode(o), 'PX', ARGV[4]) "
                    + "return 1";

    private static final String RELEASE_LUA =
            "local v = redis.call('GET', KEYS[1]) "
                    + "if not v then return 0 end "
                    + "local ok, o = pcall(cjson.decode, v) "
                    + "if not ok or type(o) ~= 'table' or o.status ~= 'INPROGRESS' then return 0 end "
                    + "if o.fingerprint ~= ARGV[1] or o.executionId ~= ARGV[2] then return -1 end "
                    + "redis.call('DEL', KEYS[1]) "
                    + "return 1";

    private final RedissonClient redissonClient;

    private final ObjectMapper objectMapper;

    private final IdempotencyProperties properties;

    @Override
    public IdempotencyResult acquire(String scope, String userId, String key, String fingerprint) {
        RBucket<String> bucket = bucket(scope, userId, key);
        String current = bucket.get();
        if (current == null) {
            KeyRecord record = new KeyRecord();
            record.setStatus(IN_PROGRESS);
            record.setFingerprint(fingerprint);
            record.setExecutionId(UUID.randomUUID().toString());
            boolean created = bucket.trySet(toJson(record),
                    properties.getInProgressTtl().toMillis(), TimeUnit.MILLISECONDS);
            return created ? IdempotencyResult.firstTime(record.getExecutionId()) : IdempotencyResult.conflict();
        }
        KeyRecord record = fromJson(current);
        if (record == null || !COMPLETED.equals(record.getStatus())) {
            return IdempotencyResult.conflict();
        }
        if (!fingerprint.equals(record.getFingerprint())) {
            return IdempotencyResult.payloadMismatch();
        }
        if (record.getResult() == null || record.getResult().isEmpty()) {
            return IdempotencyResult.resultTooLarge();
        }
        return IdempotencyResult.duplicate(record.getResult());
    }

    @Override
    public void complete(String scope, String userId, String key,
                         String fingerprint, String executionId, String resultJson) {
        Long code = eval(COMPLETE_LUA, scope, userId, key, fingerprint, executionId,
                withinLimit(resultJson) ? resultJson : "",
                String.valueOf(properties.getCompletedTtl().toMillis()));
        if (!Long.valueOf(1L).equals(code)) {
            log.warn("幂等完成标记未生效 code={} scope={} key={}", code, scope, key);
        }
    }

    @Override
    public void release(String scope, String userId, String key, String fingerprint, String executionId) {
        Long code = eval(RELEASE_LUA, scope, userId, key, fingerprint, executionId);
        if (!Long.valueOf(1L).equals(code)) {
            log.warn("幂等键未释放 code={} scope={} key={}，键将在处理中 TTL 到期后失效", code, scope, key);
        }
    }

    private Long eval(String lua, String scope, String userId, String key, Object... args) {
        return redissonClient.getScript(StringCodec.INSTANCE)
                .eval(RScript.Mode.READ_WRITE, lua, RScript.ReturnType.INTEGER,
                        Collections.singletonList(redisKey(scope, userId, key)), args);
    }

    private boolean withinLimit(String resultJson) {
        return resultJson != null
                && resultJson.getBytes(StandardCharsets.UTF_8).length <= properties.getMaxResultBytes();
    }

    private RBucket<String> bucket(String scope, String userId, String key) {
        return redissonClient.getBucket(redisKey(scope, userId, key), StringCodec.INSTANCE);
    }

    private String redisKey(String scope, String userId, String key) {
        return KEY_PREFIX + scope + ":" + userId + ":" + key;
    }

    private String toJson(KeyRecord record) {
        try {
            return objectMapper.writeValueAsString(record);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("幂等记录序列化失败", ex);
        }
    }

    private KeyRecord fromJson(String json) {
        try {
            return objectMapper.readValue(json, KeyRecord.class);
        } catch (JsonProcessingException ex) {
            log.warn("幂等记录解析失败，按脏数据处理", ex);
            return null;
        }
    }

    @Data
    private static class KeyRecord {

        private String status;

        private String fingerprint;

        private String executionId;

        private String result;
    }
}
