package com.xiongx9527.fw.plus.common.ratelimit;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 接口限流配置（{@code fw.plus.ratelimit.*}）。
 *
 * <p>缺省启用；生效范围由控制器方法上的 {@link RateLimit} 注解决定。</p>
 */
@ConfigurationProperties(prefix = RateLimitProperties.PREFIX)
public class RateLimitProperties {

    public static final String PREFIX = "fw.plus.ratelimit";

    /** 是否启用接口限流（缺省 true）。 */
    private boolean enabled = true;

    /** 默认拦截提示（注解未指定 message 时使用）。 */
    private String message = "请求过于频繁，请稍后重试";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
