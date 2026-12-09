package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import com.yomahub.akali.aop.AkaliInvocation;
import com.yomahub.akali.aop.AkaliMethodMeta;
import com.yomahub.akali.annotation.AkaliHot;
import com.yomahub.akali.config.AkaliProperty;
import com.yomahub.akali.enums.AkaliStrategyEnum;
import com.yomahub.akali.hotkey.HotKey;
import com.yomahub.akali.spring.AkaliConfigHolder;
import com.yomahub.akali.strategy.AkaliStrategy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 基于 Redis 的分布式热点缓存策略，覆盖 Akali 内置的进程内 {@code HotCache}。
 *
 * <p>热点判定命中后由本策略返回结果：先读 Redis 缓存；未命中时通过 SETNX 单飞，
 * 只放一个实例执行原方法并回填缓存，其余实例短暂等待后读取缓存。</p>
 */
public class RedisMethodHotspotStrategy implements AkaliStrategy {

    private static final Logger log = LoggerFactory.getLogger(RedisMethodHotspotStrategy.class);

    /** 只删除自己持有的锁，避免误删其它实例续期后的锁。 */
    private static final RedisScript<Long> RELEASE_LOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) end\n" +
            "return 0\n", Long.class);

    private final RedisTemplate<String, Object> cacheRedis;
    private final StringRedisTemplate redis;
    private final AkaliRedisProperties properties;

    public RedisMethodHotspotStrategy(RedisTemplate<String, Object> cacheRedis,
                                      StringRedisTemplate redis,
                                      AkaliRedisProperties properties) {
        this.cacheRedis = cacheRedis;
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public AkaliStrategyEnum getStrategy() {
        return AkaliStrategyEnum.HOT_METHOD;
    }

    @Override
    public Object process(AkaliInvocation invocation) throws Throwable {
        HotKey hotKey = invocation.getHotKey();
        if (hotKey == null) {
            return invocation.proceed();
        }

        String cacheKey = properties.getKeyPrefix() + "hot:" + hotKey.toString();
        HotValue cached = read(cacheKey);
        if (cached != null) {
            return cached.getValue();
        }

        long ttlMillis = resolveTtlMillis(invocation);
        boolean singleFlight = resolveSingleFlight();

        if (!singleFlight) {
            return loadAndCache(invocation, cacheKey, ttlMillis);
        }

        String lockKey = properties.getKeyPrefix() + "hotlock:" + hotKey.toString();
        String token = UUID.randomUUID().toString();
        Boolean acquired;
        try {
            acquired = redis.opsForValue().setIfAbsent(lockKey, token,
                    properties.getHotLockTtlSeconds(), TimeUnit.SECONDS);
        } catch (RuntimeException e) {
            logCacheFailure(e);
            return invocation.proceed();
        }

        if (Boolean.TRUE.equals(acquired)) {
            try {
                return loadAndCache(invocation, cacheKey, ttlMillis);
            } finally {
                releaseLock(lockKey, token);
            }
        }

        long deadline = System.currentTimeMillis() + Math.max(0, properties.getHotLockWaitMillis());
        while (System.currentTimeMillis() < deadline) {
            HotValue value = read(cacheKey);
            if (value != null) {
                return value.getValue();
            }
            Thread.sleep(10L);
        }
        // 等待超时：宁可执行原方法，也不让请求无限阻塞。
        return invocation.proceed();
    }

    @Override
    public void afterPass(AkaliInvocation invocation, Object result) {
        HotKey hotKey = invocation.getHotKey();
        if (hotKey == null || result == null) {
            return;
        }
        String cacheKey = properties.getKeyPrefix() + "hot:" + hotKey.toString();
        write(cacheKey, result, resolveTtlMillis(invocation));
    }

    private Object loadAndCache(AkaliInvocation invocation, String cacheKey, long ttlMillis) throws Throwable {
        Object result = invocation.proceed();
        if (result != null) {
            write(cacheKey, result, ttlMillis);
        }
        return result;
    }

    private HotValue read(String cacheKey) {
        try {
            Object value = cacheRedis.opsForValue().get(cacheKey);
            return value instanceof HotValue ? (HotValue) value : null;
        } catch (RuntimeException e) {
            logCacheFailure(e);
            return null;
        }
    }

    private void write(String cacheKey, Object result, long ttlMillis) {
        try {
            cacheRedis.opsForValue().set(cacheKey, new HotValue(result), ttlMillis, TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) {
            logCacheFailure(e);
        }
    }

    private void releaseLock(String lockKey, String token) {
        try {
            redis.execute(RELEASE_LOCK_SCRIPT, Collections.singletonList(lockKey), token);
        } catch (RuntimeException e) {
            logCacheFailure(e);
        }
    }

    private long resolveTtlMillis(AkaliInvocation invocation) {
        AkaliMethodMeta meta = invocation.getMeta();
        AkaliHot hot = meta == null ? null : meta.getHot();
        if (hot != null && hot.cacheSeconds() > 0) {
            return hot.cacheSeconds() * 1000L;
        }
        AkaliProperty akaliProperty = AkaliConfigHolder.loadProperty();
        long seconds = akaliProperty != null && akaliProperty.getHotCacheSeconds() > 0
                ? akaliProperty.getHotCacheSeconds()
                : properties.getDefaultHotCacheSeconds();
        return Math.max(1, seconds) * 1000L;
    }

    private boolean resolveSingleFlight() {
        AkaliProperty akaliProperty = AkaliConfigHolder.loadProperty();
        return akaliProperty == null || akaliProperty.isHotSingleFlight();
    }

    private void logCacheFailure(RuntimeException e) {
        log.info("[AKALI-REDIS] Redis 热点缓存访问失败，已降级为直接调用原方法: {}", e.getMessage());
    }

    /** 包装一层，避免缓存值为 null 时被误判为缓存未命中。 */
    public static class HotValue {
        private Object value;

        public HotValue() {
        }

        public HotValue(Object value) {
            this.value = value;
        }

        public Object getValue() {
            return value;
        }

        public void setValue(Object value) {
            this.value = value;
        }
    }
}
