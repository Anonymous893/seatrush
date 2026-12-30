package com.seatrush.events;

import com.seatrush.events.EventDtos.EventDetail;
import com.seatrush.events.EventDtos.PageView;
import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;

/** Typed JSON caches. If Redis is down, reads fall through to Postgres instead of failing. */
@Configuration
class CacheConfig implements CachingConfigurer {

    @Bean
    RedisCacheManagerBuilderCustomizer cacheTypes(JsonMapper json) {
        var types = json.getTypeFactory();
        JavaType page = types.constructParametricType(PageView.class, EventDtos.EventSummary.class);
        return builder -> builder
                .withCacheConfiguration(EventService.SEARCH_CACHE, cache(json, page, Duration.ofSeconds(60)))
                .withCacheConfiguration(EventService.DETAIL_CACHE,
                        cache(json, types.constructType(EventDetail.class), Duration.ofMinutes(5)));
    }

    private static RedisCacheConfiguration cache(JsonMapper json, JavaType type, Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig().entryTtl(ttl).serializeValuesWith(
                SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(json, type)));
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
