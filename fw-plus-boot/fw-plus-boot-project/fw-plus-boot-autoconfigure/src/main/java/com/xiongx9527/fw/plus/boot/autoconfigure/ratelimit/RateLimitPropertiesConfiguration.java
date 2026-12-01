package com.xiongx9527.fw.plus.boot.autoconfigure.ratelimit;

import com.xiongx9527.fw.plus.common.ratelimit.RateLimitProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 限流配置属性装配：与 {@link RateLimitAutoConfiguration} 分离，保证关闭时仍可注入属性。 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RateLimitProperties.class)
public class RateLimitPropertiesConfiguration {
}
