package com.xiongx9527.fw.plus.boot.autoconfigure.akali.redis;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yomahub.akali.strategy.AkaliStrategy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.StringRedisSerializer;

/**
 * Akali Redis 扩展自动配置。
 *
 * <p>引入本 starter 且classpath 中存在 Akali 与 Redis 时自动生效，
 * 把 {@code @AkaliFallback} / {@code @AkaliHot} 的限流与热点缓存切换到 Redis。</p>
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass({AkaliStrategy.class, RedisConnectionFactory.class})
@ConditionalOnBean(RedisConnectionFactory.class)
@ConditionalOnProperty(prefix = AkaliRedisProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@AutoConfigureAfter(RedisAutoConfiguration.class)
@EnableConfigurationProperties(AkaliRedisProperties.class)
public class AkaliRedisAutoConfiguration {

    @Bean(autowireCandidate = false)
    @ConditionalOnMissingBean(name = "akaliStringRedisTemplate")
    public StringRedisTemplate akaliStringRedisTemplate(RedisConnectionFactory connectionFactory) {
        // autowireCandidate=false：此 bean 仅供 akali 内部按名注入，
        // 不参与业务侧 StringRedisTemplate 的类型自动装配（避免与应用的 stringRedisTemplate 冲突）。
        return new StringRedisTemplate(connectionFactory);
    }

    @Bean
    @ConditionalOnMissingBean(name = "akaliCacheRedisTemplate")
    public RedisTemplate<String, Object> akaliCacheRedisTemplate(RedisConnectionFactory connectionFactory,
                                                                 ObjectProvider<ObjectMapper> objectMapperProvider) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        ObjectMapper objectMapper = objectMapperProvider.getIfAvailable(ObjectMapper::new).copy();
        // 必须写入类型信息，否则缓存的包装对象会被反序列化成 Map，导致命中判定失效。
        objectMapper.activateDefaultTyping(objectMapper.getPolymorphicTypeValidator(),
                ObjectMapper.DefaultTyping.NON_FINAL, JsonTypeInfo.As.PROPERTY);
        GenericJackson2JsonRedisSerializer serializer = new GenericJackson2JsonRedisSerializer(objectMapper);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(serializer);
        template.setHashValueSerializer(serializer);
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    @ConditionalOnMissingBean
    public RedisAkaliMethodResolver akaliRedisMethodResolver(StringRedisTemplate akaliStringRedisTemplate,
                                                             AkaliRedisProperties properties) {
        return new RedisAkaliMethodResolver(akaliStringRedisTemplate, properties);
    }

    @Bean
    @ConditionalOnMissingBean
    public RedisMethodHotspotStrategy akaliRedisMethodHotspotStrategy(
            RedisTemplate<String, Object> akaliCacheRedisTemplate,
            StringRedisTemplate akaliStringRedisTemplate,
            AkaliRedisProperties properties) {
        return new RedisMethodHotspotStrategy(akaliCacheRedisTemplate, akaliStringRedisTemplate, properties);
    }

    @Bean
    public AkaliRedisResolverInitializer akaliRedisResolverInitializer(
            ConfigurableListableBeanFactory beanFactory,
            RedisAkaliMethodResolver resolver) {
        return new AkaliRedisResolverInitializer(beanFactory, resolver);
    }
}
