package com.berkay.ordermanagementservice.config;

import com.berkay.ordermanagementservice.dto.ProductResponse;
import com.berkay.ordermanagementservice.service.ProductCache;
import io.lettuce.core.ClientOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.boot.data.redis.autoconfigure.LettuceClientOptionsBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import java.time.Duration;

/**
 * Redis is optional while the app runs: if it fails, reads go to the database.
 * The cache runs outside the transaction, so a cache hit doesn't take a database connection.
 */
@Configuration
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
public class RedisConfig implements CachingConfigurer
{
    @Bean
    public RedisCacheManagerBuilderCustomizer productCacheSettings(@Value("${app.product-cache.ttl}") Duration ttl, RedisConnectionFactory connectionFactory)
    {
        // By default writes and evictions happen in the background, so a reader could still get the old value,
        // or a late write could even bring it back after the eviction.
        RedisCacheWriter writer = RedisCacheWriter.create(connectionFactory,
                config -> config.immediateWrites().batchStrategy(BatchStrategies.scan(1000)));
        RedisCacheConfiguration products = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(ttl)
                .serializeValuesWith(SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(ProductResponse.class)));
        return builder -> builder.cacheWriter(writer).withCacheConfiguration(ProductCache.NAME, products).enableStatistics();
    }

    /** Fail at once while disconnected instead of queueing commands until the timeout. */
    @Bean
    public LettuceClientOptionsBuilderCustomizer rejectCommandsWhileDisconnected()
    {
        return options -> options.disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS);
    }

    @Override
    public CacheErrorHandler errorHandler()
    {
        return new LoggingCacheErrorHandler();
    }
}
