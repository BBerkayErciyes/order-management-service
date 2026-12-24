package com.berkay.ordermanagementservice.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Collection;
import java.util.function.Consumer;

/**
 * Removes changed products from the cache once the change is committed. Earlier, another request could
 * put the old value back. A Redis error is only logged: the change is already saved, and entries expire soon.
 */
@Component
public class ProductCache
{
    public static final String NAME = "products";

    private static final Logger log = LoggerFactory.getLogger(ProductCache.class);

    private final CacheManager cacheManager;

    public ProductCache(CacheManager cacheManager)
    {
        this.cacheManager = cacheManager;
    }

    public void evictAfterCommit(Collection<Long> productIds)
    {
        afterCommit(cache -> productIds.forEach(cache::evict));
    }

    public void clearAfterCommit()
    {
        afterCommit(Cache::clear);
    }

    private void afterCommit(Consumer<Cache> action)
    {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
        {
            @Override
            public void afterCommit()
            {
                try
                {
                    action.accept(cacheManager.getCache(NAME));
                }
                catch (RuntimeException e)
                {
                    log.warn("Could not evict products from the cache", e);
                }
            }
        });
    }
}
