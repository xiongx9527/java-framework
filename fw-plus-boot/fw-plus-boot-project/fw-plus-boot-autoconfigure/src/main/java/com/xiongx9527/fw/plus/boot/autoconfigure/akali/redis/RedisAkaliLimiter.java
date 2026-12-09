package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import com.yomahub.akali.hotkey.HotKey;
import com.yomahub.akali.limiter.AkaliLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.Collections;
import java.util.UUID;

/**
 * 基于 Redis 的 Akali 分布式限流器。
 *
 * <p>替换 Akali 自带的进程内 limiter，使降级阈值与热点判定在多个实例之间共享：</p>
 * <ul>
 *   <li>QPS 维度：滑动窗口（ZSET），窗口长度取注解的 duration，降级场景为 1 秒；</li>
 *   <li>并发维度：Redis 计数器 + TTL，{@link #exit(HotKey)} 负责递减。</li>
 * </ul>
 *
 * <p>Redis 异常时按 {@code failOpen} 放行，避免限流组件故障中断业务。</p>
 */
public class RedisAkaliLimiter implements AkaliLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisAkaliLimiter.class);

    /** 滑动窗口计数：清理过期点、写入当前点、统计窗口内总数。 */
    private static final RedisScript<Long> WINDOW_SCRIPT = new DefaultRedisScript<>(
            "local key = KEYS[1]\n" +
            "local now = tonumber(ARGV[1])\n" +
            "local window = tonumber(ARGV[2])\n" +
            "local limit = tonumber(ARGV[3])\n" +
            "local member = ARGV[4]\n" +
            "redis.call('ZREMRANGEBYSCORE', key, 0, now - window)\n" +
            "redis.call('ZADD', key, now, member)\n" +
            "redis.call('PEXPIRE', key, window + 1000)\n" +
            "if redis.call('ZCARD', key) <= limit then return 1 end\n" +
            "return 0\n", Long.class);

    /** 并发进入：超限则回滚计数。 */
    private static final RedisScript<Long> CONCURRENCY_ENTER_SCRIPT = new DefaultRedisScript<>(
            "local key = KEYS[1]\n" +
            "local limit = tonumber(ARGV[1])\n" +
            "local ttl = tonumber(ARGV[2])\n" +
            "local c = redis.call('INCR', key)\n" +
            "redis.call('EXPIRE', key, ttl)\n" +
            "if c <= limit then return 1 end\n" +
            "redis.call('DECR', key)\n" +
            "return 0\n", Long.class);

    /** 并发退出：计数不低于 0，并续期防止实例崩溃后残留。 */
    private static final RedisScript<Long> CONCURRENCY_EXIT_SCRIPT = new DefaultRedisScript<>(
            "local key = KEYS[1]\n" +
            "local ttl = tonumber(ARGV[1])\n" +
            "local c = redis.call('DECR', key)\n" +
            "if c < 0 then redis.call('SET', key, 0) c = 0 end\n" +
            "redis.call('EXPIRE', key, ttl)\n" +
            "return c\n", Long.class);

    private final StringRedisTemplate redis;
    private final String resourceKey;
    private final AkaliRedisProperties properties;
    private final boolean concurrency;
    private final long limit;
    private final long windowMillis;

    public RedisAkaliLimiter(StringRedisTemplate redis, String resourceKey, AkaliRedisProperties properties,
                             boolean concurrency, long limit, long windowMillis) {
        this.redis = redis;
        this.resourceKey = resourceKey;
        this.properties = properties;
        this.concurrency = concurrency;
        this.limit = limit;
        this.windowMillis = windowMillis;
    }

    @Override
    public boolean tryEnter(HotKey hotKey) {
        String key = keyOf(hotKey);
        try {
            Long admitted;
            if (concurrency) {
                admitted = redis.execute(CONCURRENCY_ENTER_SCRIPT, Collections.singletonList(key),
                        String.valueOf(limit), String.valueOf(properties.getConcurrencyTtlSeconds()));
            } else {
                admitted = redis.execute(WINDOW_SCRIPT, Collections.singletonList(key),
                        String.valueOf(System.currentTimeMillis()), String.valueOf(windowMillis),
                        String.valueOf(limit), UUID.randomUUID().toString());
            }
            return admitted != null && admitted == 1L;
        } catch (RuntimeException e) {
            logLimitFailure(e);
            return properties.isFailOpen();
        }
    }

    @Override
    public void exit(HotKey hotKey) {
        if (!concurrency) {
            return;
        }
        String key = keyOf(hotKey);
        try {
            redis.execute(CONCURRENCY_EXIT_SCRIPT, Collections.singletonList(key),
                    String.valueOf(properties.getConcurrencyTtlSeconds()));
        } catch (RuntimeException e) {
            logLimitFailure(e);
        }
    }

    private String keyOf(HotKey hotKey) {
        // @AkaliFallback 策略下 Akali 传入的 hotKey 为 null，按资源维度计数；
        // @AkaliHot 策略下 hotKey 已经包含了资源名与参数哈希。
        String target = hotKey == null ? resourceKey : hotKey.toString();
        return properties.getKeyPrefix() + "limiter:" + target + (concurrency ? ":c" : ":w");
    }

    private void logLimitFailure(RuntimeException e) {
        if (properties.isFailOpen()) {
            log.info("[AKALI-REDIS] Redis 限流访问失败，按配置放行: {}", e.getMessage());
        } else {
            log.warn("[AKALI-REDIS] Redis 限流访问失败，按配置拒绝: {}", e.getMessage());
        }
    }
}
