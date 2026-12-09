package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import com.yomahub.akali.annotation.AkaliFallback;
import com.yomahub.akali.annotation.AkaliHot;
import com.yomahub.akali.enums.FlowGradeEnum;
import com.yomahub.akali.spring.AkaliAutoConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Akali Redis 扩展端到端测试：验证注解经 Akali AOP 后确实走 Redis 限流与热点缓存。
 */
@SpringBootTest(classes = AkaliRedisIntegrationTest.TestApp.class, properties = {
        "spring.redis.host=127.0.0.1",
        "spring.redis.port=6379",
        "spring.redis.password=Redis@123456",
        "fw.plus.akali.redis.key-prefix=test:akali:e2e:"
})
class AkaliRedisIntegrationTest {

    private static final String KEY_PREFIX = "test:akali:e2e:";

    @Autowired
    private TestService testService;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @BeforeEach
    void clean() {
        Set<String> keys = stringRedisTemplate.keys(KEY_PREFIX + "*");
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    @Test
    void hotMethodResultIsCachedInRedis() {
        String first = testService.hot("sku-1");
        String second = testService.hot("sku-1");

        assertThat(first).isEqualTo("v1");
        assertThat(second).isEqualTo("v1");
        assertThat(testService.hotCalls()).isEqualTo(1);
        assertThat(stringRedisTemplate.keys(KEY_PREFIX + "hot:*")).isNotEmpty();
    }

    @Test
    void fallbackIsTriggeredByRedisCounter() {
        assertThat(testService.limited()).isEqualTo("ok");
        assertThat(testService.limited()).isEqualTo("ok");
        assertThat(testService.limited()).isEqualTo("fallback");
        assertThat(testService.fallbackCalls()).isEqualTo(1);
        assertThat(stringRedisTemplate.keys(KEY_PREFIX + "limiter:*")).isNotEmpty();
    }

    @SpringBootConfiguration
    @Import({RedisAutoConfiguration.class, AkaliAutoConfiguration.class, AkaliRedisAutoConfiguration.class})
    static class TestApp {

        @Bean
        TestService testService() {
            return new TestService();
        }
    }

    public static class TestService {

        private final AtomicInteger hotCalls = new AtomicInteger();
        private final AtomicInteger fallbackCalls = new AtomicInteger();

        @AkaliHot(grade = FlowGradeEnum.FLOW_GRADE_QPS, count = 1, duration = 5, cacheSeconds = 3)
        public String hot(String sku) {
            return "v" + hotCalls.incrementAndGet();
        }

        @AkaliFallback(grade = FlowGradeEnum.FLOW_GRADE_QPS, count = 2)
        public String limited() {
            return "ok";
        }

        public String limitedFallback() {
            fallbackCalls.incrementAndGet();
            return "fallback";
        }

        int hotCalls() {
            return hotCalls.get();
        }

        int fallbackCalls() {
            return fallbackCalls.get();
        }
    }
}
