package com.ledgercfo.musicinsights.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

/**
 * In-process Caffeine cache for the iTunes proxy.
 *
 * <p>Chosen over Redis deliberately: the cached data is public, cheap to re-fetch and
 * only needs to survive minutes, so a network hop and another deployed service would buy
 * nothing. The trade-off is that each backend instance keeps its own copy, which is fine
 * at this scale and documented in the README.
 */
@Configuration
public class CacheConfig {

    public static final String ITUNES_SEARCH_CACHE = "itunesSearch";
    public static final String ITUNES_LOOKUP_CACHE = "itunesLookup";

    @Bean
    public CacheManager cacheManager(AppProperties properties) {
        AppProperties.Itunes cfg = properties.itunes();

        CaffeineCacheManager manager =
                new CaffeineCacheManager(ITUNES_SEARCH_CACHE, ITUNES_LOOKUP_CACHE);
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(cfg.cacheTtlMinutes(), TimeUnit.MINUTES)
                .maximumSize(cfg.cacheMaxEntries())
                .recordStats());
        // Null values stay cacheable on purpose: a lookup for an id Apple does not know
        // should be remembered as "not found" rather than re-queried on every attempt.
        manager.setAllowNullValues(true);
        return manager;
    }
}
