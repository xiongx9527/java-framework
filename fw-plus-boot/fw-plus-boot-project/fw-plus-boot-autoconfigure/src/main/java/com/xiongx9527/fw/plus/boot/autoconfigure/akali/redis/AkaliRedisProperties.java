package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Akali Redis 扩展配置。
 *
 * <p>本扩展默认开启。接入后 {@code @AkaliFallback} / {@code @AkaliHot} 的限流判定与热点缓存
 * 由进程内切换到 Redis，从而在多实例之间共享配额与热点数据。</p>
 */
@ConfigurationProperties(prefix = AkaliRedisProperties.PREFIX)
public class AkaliRedisProperties {

    public static final String PREFIX = "fw.plus.akali.redis";

    /** 是否启用 Redis 扩展。 */
    private boolean enabled = true;

    /** Redis key 前缀。 */
    private String keyPrefix = "fw:akali:";

    /** Redis 访问异常时是否放行（true=放行，false=拒绝）。 */
    private boolean failOpen = true;

    /** 并发维度计数器 key 的过期秒数，防止实例崩溃后计数永久残留。 */
    private long concurrencyTtlSeconds = 30;

    /** 热点缓存单飞未命中时，等待其它实例回填结果的最长毫秒数。 */
    private long hotLockWaitMillis = 2000;

    /** 热点缓存单飞锁的过期秒数。 */
    private long hotLockTtlSeconds = 5;

    /** 注解未指定 cacheSeconds、Akali 自身配置也缺省时使用的热点缓存秒数。 */
    private long defaultHotCacheSeconds = 60;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public boolean isFailOpen() {
        return failOpen;
    }

    public void setFailOpen(boolean failOpen) {
        this.failOpen = failOpen;
    }

    public long getConcurrencyTtlSeconds() {
        return concurrencyTtlSeconds;
    }

    public void setConcurrencyTtlSeconds(long concurrencyTtlSeconds) {
        this.concurrencyTtlSeconds = concurrencyTtlSeconds;
    }

    public long getHotLockWaitMillis() {
        return hotLockWaitMillis;
    }

    public void setHotLockWaitMillis(long hotLockWaitMillis) {
        this.hotLockWaitMillis = hotLockWaitMillis;
    }

    public long getHotLockTtlSeconds() {
        return hotLockTtlSeconds;
    }

    public void setHotLockTtlSeconds(long hotLockTtlSeconds) {
        this.hotLockTtlSeconds = hotLockTtlSeconds;
    }

    public long getDefaultHotCacheSeconds() {
        return defaultHotCacheSeconds;
    }

    public void setDefaultHotCacheSeconds(long defaultHotCacheSeconds) {
        this.defaultHotCacheSeconds = defaultHotCacheSeconds;
    }
}
