package com.xiongx9527.fw.plus.boot.autoconfigure.ratelimit;

import com.xiongx9527.fw.plus.common.ratelimit.RateLimitProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口限流自动配置：{@code @RateLimit} 注解 + Sentinel AOP 切面。
 *
 * <p>装配约定：</p>
 * <ul>
 *   <li>仅在 Sentinel core 在 classpath 且 {@code fw.plus.ratelimit.enabled=true}（缺省 true）时装配；</li>
 *   <li>业务侧可提供自己的 {@link RateLimitAspect} bean 覆盖默认实现；</li>
 *   <li>Sentinel 规则由切面懒注册，无需外部配置文件。</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(name = {
        "org.aspectj.lang.annotation.Aspect",
        "com.alibaba.csp.sentinel.SphU",
        "com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager"
})
@ConditionalOnProperty(prefix = RateLimitProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
public class RateLimitAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public RateLimitAspect rateLimitAspect(RateLimitProperties properties) {
        return new RateLimitAspect(properties);
    }
}
