package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.exception.TooManyLoginAttemptsException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginRateLimiterTest
{
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private final Clock clock = mock(Clock.class);
    private final LoginAttemptStore store = new InMemoryLoginAttemptStore(clock);
    private final LoginRateLimiter limiter = new LoginRateLimiter(3, 5, Duration.ofMinutes(15), store, store, new AppMetrics(new SimpleMeterRegistry()));

    @BeforeEach
    void setUp()
    {
        when(clock.instant()).thenReturn(START);
    }

    private void fail(String email, String address, int times)
    {
        IntStream.range(0, times).forEach(i -> limiter.beforeLogin(email, address));
    }

    @Test
    void blocksAnAccountUntilThePeriodEnds()
    {
        fail("a", "1.1.1.1", 3);
        when(clock.instant()).thenReturn(START.plusSeconds(600));
        assertThatThrownBy(() -> limiter.beforeLogin("a", "1.1.1.1"))
                .isInstanceOfSatisfying(TooManyLoginAttemptsException.class, e -> assertThat(e.getRetryAfterSeconds()).isEqualTo(300));

        when(clock.instant()).thenReturn(START.plusSeconds(900));
        assertThatCode(() -> limiter.beforeLogin("a", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void anotherAddressCannotLockTheOwnerOut()
    {
        fail("a", "6.6.6.6", 3);
        assertThatCode(() -> limiter.beforeLogin("a", "1.1.1.1")).doesNotThrowAnyException();
    }

    @Test
    void blocksAnAddressThatTriesManyAccounts()
    {
        IntStream.range(0, 5).forEach(i -> limiter.beforeLogin("user" + i, "1.1.1.1"));
        assertThatThrownBy(() -> limiter.beforeLogin("user9", "1.1.1.1")).isInstanceOf(TooManyLoginAttemptsException.class);
    }

    @Test
    void successfulLoginsDoNotCount()
    {
        for (int i = 0; i < 20; i++)
        {
            limiter.beforeLogin("a", "1.1.1.1");
            limiter.loginSucceeded("a", "1.1.1.1");
        }
    }

    @Test
    void parallelAttemptsCannotPassTheLimit()
    {
        AtomicInteger allowed = new AtomicInteger();
        IntStream.range(0, 200).parallel().forEach(i ->
        {
            try
            {
                limiter.beforeLogin("a", "1.1.1.1");
                allowed.incrementAndGet();
            }
            catch (TooManyLoginAttemptsException e)
            {
                // expected for all but three
            }
        });
        assertThat(allowed).hasValue(3);
    }
}
