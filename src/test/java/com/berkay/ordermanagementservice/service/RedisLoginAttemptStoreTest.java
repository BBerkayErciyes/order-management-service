package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.IntegrationTest;
import com.berkay.ordermanagementservice.exception.TooManyLoginAttemptsException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RedisLoginAttemptStoreTest extends IntegrationTest
{
    private static final Duration PERIOD = Duration.ofMinutes(15);

    @Autowired
    private RedisLoginAttemptStore store;

    private LoginRateLimiter newInstance()
    {
        return new LoginRateLimiter(3, 50, PERIOD, store, new InMemoryLoginAttemptStore(Clock.systemUTC()),
                new AppMetrics(new SimpleMeterRegistry()));
    }

    @Test
    void instancesShareTheCount()
    {
        LoginRateLimiter first = newInstance();
        LoginRateLimiter second = newInstance();
        first.beforeLogin("a", "1.1.1.1");
        second.beforeLogin("a", "1.1.1.1");
        first.beforeLogin("a", "1.1.1.1");
        assertThatThrownBy(() -> second.beforeLogin("a", "1.1.1.1")).isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void countsExactlyUnderLoadAndExpires()
    {
        AtomicInteger allowed = new AtomicInteger();
        IntStream.range(0, 200).parallel().forEach(i ->
        {
            if (store.add("login:test", PERIOD).count() <= 3)
            {
                allowed.incrementAndGet();
            }
        });
        assertThat(allowed).hasValue(3);
        assertThat(store.add("login:test", PERIOD).remaining()).isPositive().isLessThanOrEqualTo(PERIOD);
    }

    @Test
    void takingBackNeverGoesBelowZero()
    {
        store.add("login:test", PERIOD);
        store.add("login:test", PERIOD);
        store.takeBack("login:test");
        store.takeBack("login:test");
        store.takeBack("login:test");
        assertThat(store.add("login:test", PERIOD).count()).isEqualTo(1);
    }
}
