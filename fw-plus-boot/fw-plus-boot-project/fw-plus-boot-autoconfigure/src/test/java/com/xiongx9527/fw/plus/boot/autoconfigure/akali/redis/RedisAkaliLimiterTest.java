package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RedisAkaliLimiter} 真实 Redis 集成测试。
 */
class RedisAkaliLimiterTest {

    private static final String PREFIX = "test:akali:redis-limiter:";

    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate redis;
    private AkaliRedisProperties properties;

    @BeforeEach
    void setUp() {
        connectionFactory = new LettuceConnectionFactory("127.0.0.1", 6379);
        connectionFactory.setPassword("Redis@123456");
        connectionFactory.afterPropertiesSet();
        redis = new StringRedisTemplate(connectionFactory);
        redis.afterPropertiesSet();
        clean();
        properties = new AkaliRedisProperties();
        properties.setKeyPrefix(PREFIX);
    }

    @AfterEach
    void tearDown() {
        clean();
        connectionFactory.destroy();
    }

    private void clean() {
        Set<String> keys = redis.keys(PREFIX + "*");
        if (keys != null && !keys.isEmpty()) {
            redis.delete(keys);
        }
    }

    @Test
    void qpsLimitIsEnforcedAcrossCalls() {
        RedisAkaliLimiter limiter = new RedisAkaliLimiter(redis, "qpsResource", properties, false, 2, 5000);

        assertThat(limiter.tryEnter(null)).isTrue();
        assertThat(limiter.tryEnter(null)).isTrue();
        assertThat(limiter.tryEnter(null)).isFalse();
        assertThat(redis.keys(PREFIX + "limiter:qpsResource:w")).hasSize(1);
    }

    @Test
    void concurrencyLimitIsReleasedOnExit() {
        RedisAkaliLimiter limiter = new RedisAkaliLimiter(redis, "concurrentResource", properties, true, 1, 30);

        assertThat(limiter.tryEnter(null)).isTrue();
        assertThat(limiter.tryEnter(null)).isFalse();

        limiter.exit(null);

        assertThat(limiter.tryEnter(null)).isTrue();
    }
}
