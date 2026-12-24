package com.berkay.ordermanagementservice.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.List;

/** Shared by all instances. The scripts run as one step in Redis, so a counter can't end up without an expiry. */
@Component
class RedisLoginAttemptStore implements LoginAttemptStore
{
    private static final RedisScript<List> ADD = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            local ttl = redis.call('PTTL', KEYS[1])
            if ttl < 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[1])
                ttl = tonumber(ARGV[1])
            end
            return {count, ttl}""", List.class);

    private static final RedisScript<Long> TAKE_BACK = RedisScript.of("""
            local count = tonumber(redis.call('GET', KEYS[1]) or '0')
            if count > 1 then return redis.call('DECR', KEYS[1]) end
            return redis.call('DEL', KEYS[1])""", Long.class);

    private final StringRedisTemplate redis;

    RedisLoginAttemptStore(StringRedisTemplate redis)
    {
        this.redis = redis;
    }

    @Override
    public Attempts add(String key, Duration period)
    {
        List<?> result = redis.execute(ADD, List.of(key), String.valueOf(period.toMillis()));
        return new Attempts((Long) result.get(0), Duration.ofMillis((Long) result.get(1)));
    }

    @Override
    public void takeBack(String key)
    {
        redis.execute(TAKE_BACK, List.of(key));
    }

    @Override
    public void clear(String key)
    {
        redis.delete(key);
    }
}
