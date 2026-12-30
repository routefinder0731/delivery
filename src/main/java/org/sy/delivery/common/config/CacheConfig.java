package org.sy.delivery.common.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.sy.delivery.store.dto.StoreResponse;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.List;

@Configuration   // 설정 클래스라고 스프링에 알림 (이게 없으면 @Bean이 등록 안 됨)
@EnableCaching   // @Cacheable·@CacheEvict를 동작하게 켬
public class CacheConfig {

    public static final String STORES_IN_DONG = "storesInDong";   // 캐시 이름 (오타 방지용 상수)

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {

        // 재료 1. 값 타입: "List<StoreResponse>"라고 Jackson에 알려 줌
        JavaType storeListType = JsonMapper.shared().getTypeFactory()
                .constructCollectionType(List.class, StoreResponse.class);

        // 재료 2. 가게 목록 캐시 설정: TTL 10분 + JSON 직렬화
        RedisCacheConfiguration storesConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .disableCachingNullValues()
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(storeListType)));

        // 재료 3. 조립: 연결 정보 + 캐시 이름별 설정 + 커밋 후 반영
        return RedisCacheManager.builder(connectionFactory)
                .withCacheConfiguration(STORES_IN_DONG, storesConfig)
                .transactionAware()
                .build();
    }
}
