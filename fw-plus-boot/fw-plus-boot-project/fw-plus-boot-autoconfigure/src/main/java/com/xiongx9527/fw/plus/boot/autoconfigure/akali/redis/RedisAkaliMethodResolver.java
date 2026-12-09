package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import com.yomahub.akali.aop.AkaliMethodMeta;
import com.yomahub.akali.aop.AkaliMethodResolver;
import com.yomahub.akali.annotation.AkaliFallback;
import com.yomahub.akali.annotation.AkaliHot;
import com.yomahub.akali.enums.FlowGradeEnum;
import com.yomahub.akali.limiter.AkaliLimiter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * 在 Akali 解析注解元数据时，把进程内 limiter 替换为 {@link RedisAkaliLimiter}。
 *
 * <p>Akali 的 limiter 由 {@code AkaliMethodResolver} 创建并保存在 {@code AkaliMethodMeta}
 * 中，没有公开的替换入口；这里继承 resolver，在父类解析完成后通过反射写回该字段。</p>
 */
public class RedisAkaliMethodResolver extends AkaliMethodResolver {

    private static final Logger log = LoggerFactory.getLogger(RedisAkaliMethodResolver.class);

    private static final Field LIMITER_FIELD = findLimiterField();

    private final StringRedisTemplate redis;
    private final AkaliRedisProperties properties;

    public RedisAkaliMethodResolver(StringRedisTemplate redis, AkaliRedisProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    public AkaliMethodMeta resolve(Method method, Class<?> targetClass) {
        AkaliMethodMeta meta = super.resolve(method, targetClass);
        if (meta == null) {
            return null;
        }

        AkaliHot hot = meta.getHot();
        if (hot != null) {
            long windowMillis = hot.grade() == FlowGradeEnum.FLOW_GRADE_QPS
                    ? Math.max(1, hot.duration()) * 1000L
                    : 1000L;
            replaceLimiter(meta, hot.grade(), hot.count(), windowMillis);
            return meta;
        }

        AkaliFallback fallback = meta.getFallback();
        if (fallback != null) {
            replaceLimiter(meta, fallback.grade(), fallback.count(), 1000L);
        }
        return meta;
    }

    private void replaceLimiter(AkaliMethodMeta meta, FlowGradeEnum grade, long count, long windowMillis) {
        if (LIMITER_FIELD == null) {
            return;
        }
        try {
            AkaliLimiter limiter = new RedisAkaliLimiter(redis, meta.getResourceKey(), properties,
                    grade == FlowGradeEnum.FLOW_GRADE_THREAD, count, windowMillis);
            ReflectionUtils.setField(LIMITER_FIELD, meta, limiter);
        } catch (RuntimeException e) {
            log.warn("[AKALI-REDIS] 替换 {} 的限流器失败，保留 Akali 本地限流器: {}",
                    meta.getResourceKey(), e.getMessage());
        }
    }

    private static Field findLimiterField() {
        Field field = ReflectionUtils.findField(AkaliMethodMeta.class, "limiter");
        if (field != null) {
            ReflectionUtils.makeAccessible(field);
        } else {
            log.warn("[AKALI-REDIS] 未找到 AkaliMethodMeta.limiter 字段，Redis 限流不生效");
        }
        return field;
    }
}
