package com.berkay.ordermanagementservice.service;

import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Used while Redis is down. Each instance counts on its own then. */
@Component
class InMemoryLoginAttemptStore implements LoginAttemptStore
{
    private static final int CLEANUP_SIZE = 10_000;

    private record Window(Instant resetAt, long count)
    {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    InMemoryLoginAttemptStore(Clock clock)
    {
        this.clock = clock;
    }

    @Override
    public Attempts add(String key, Duration period)
    {
        Instant now = clock.instant();
        if (windows.size() > CLEANUP_SIZE)
        {
            windows.values().removeIf(window -> !now.isBefore(window.resetAt()));
        }
        Window window = windows.compute(key, (k, old) -> old == null || !now.isBefore(old.resetAt())
                ? new Window(now.plus(period), 1)
                : new Window(old.resetAt(), old.count() + 1));
        return new Attempts(window.count(), Duration.between(now, window.resetAt()));
    }

    @Override
    public void takeBack(String key)
    {
        windows.computeIfPresent(key, (k, window) -> window.count() <= 1 ? null : new Window(window.resetAt(), window.count() - 1));
    }

    @Override
    public void clear(String key)
    {
        windows.remove(key);
    }
}
