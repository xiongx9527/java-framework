package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import com.yomahub.akali.aop.AkaliAdvisor;
import com.yomahub.akali.aop.AkaliInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Field;

/**
 * 把 Redis 版 resolver 注入到 Akali 内部创建的 Advisor 中。
 *
 * <p>Akali 通过 {@code BeanDefinitionRegistryPostProcessor} 自行注册 Advisor，
 *  Advisor 又自行 new 出 interceptor/resolver，没有暴露 Spring bean 替换点。
 *  这里在单例初始化完成后反射替换 resolver 字段，使后续注解解析走 Redis 限流。</p>
 */
public class AkaliRedisResolverInitializer implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(AkaliRedisResolverInitializer.class);

    /** 与 com.yomahub.akali.spring.AkaliRegistrar.ADVISOR_BEAN_NAME 保持一致。 */
    static final String ADVISOR_BEAN_NAME = "com.yomahub.akali.aop.internalAkaliAdvisor";

    private static final Field INTERCEPTOR_FIELD = findField(AkaliAdvisor.class, "interceptor");
    private static final Field RESOLVER_FIELD = findField(AkaliInterceptor.class, "resolver");

    private final ConfigurableListableBeanFactory beanFactory;
    private final RedisAkaliMethodResolver resolver;

    public AkaliRedisResolverInitializer(ConfigurableListableBeanFactory beanFactory,
                                         RedisAkaliMethodResolver resolver) {
        this.beanFactory = beanFactory;
        this.resolver = resolver;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (!beanFactory.containsBean(ADVISOR_BEAN_NAME)) {
            log.debug("[AKALI-REDIS] 未发现 Akali Advisor，跳过 resolver 注入");
            return;
        }
        if (INTERCEPTOR_FIELD == null || RESOLVER_FIELD == null) {
            log.warn("[AKALI-REDIS] Akali 内部字段不可访问，Redis 限流不生效");
            return;
        }
        try {
            Object advisor = beanFactory.getBean(ADVISOR_BEAN_NAME);
            Object interceptor = ReflectionUtils.getField(INTERCEPTOR_FIELD, advisor);
            if (interceptor == null) {
                log.warn("[AKALI-REDIS] Akali Advisor 中没有 interceptor，跳过 resolver 注入");
                return;
            }
            ReflectionUtils.setField(RESOLVER_FIELD, interceptor, resolver);
            log.info("[AKALI-REDIS] 已启用 Redis 分布式限流与热点缓存");
        } catch (RuntimeException e) {
            log.warn("[AKALI-REDIS] 注入 Akali resolver 失败，保留 Akali 本地实现: {}", e.getMessage());
        }
    }

    private static Field findField(Class<?> type, String name) {
        Field field = ReflectionUtils.findField(type, name);
        if (field != null) {
            ReflectionUtils.makeAccessible(field);
        }
        return field;
    }
}
