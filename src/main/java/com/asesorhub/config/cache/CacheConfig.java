package com.asesorhub.config.cache;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

import java.util.concurrent.TimeUnit;

import static com.asesorhub.utils.Constants.LOGIN_ATTEMPTS_CACHE;
import static com.asesorhub.utils.Constants.LOGIN_LOCKOUT_DURATION_MINUTES;

@Configuration
@EnableCaching
public class CacheConfig {

    @Primary
    @Bean(name = "cacheManagerLogin")
    public CacheManager cacheManagerLogin() {
        CaffeineCacheManager cacheManager = new CaffeineCacheManager(LOGIN_ATTEMPTS_CACHE);
        cacheManager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(LOGIN_LOCKOUT_DURATION_MINUTES, TimeUnit.MINUTES)
                .maximumSize(10_000));
        return cacheManager;
    }
}
