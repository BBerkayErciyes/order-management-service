package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.exception.TooManyLoginAttemptsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limits failed logins per account and address, and per address over all accounts.
 * Kept in memory, so each instance counts on its own and a restart clears it.
 */
@Component
public class LoginRateLimiter
{
    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);
    private static final int CLEANUP_SIZE = 10_000;

    private record Window(Instant resetAt, int attempts)
    {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final int maxPerAccount;
    private final int maxPerAddress;
    private final Duration period;
    private final Clock clock;

    public LoginRateLimiter(@Value("${app.login-limit.per-account}") int maxPerAccount,
                            @Value("${app.login-limit.per-address}") int maxPerAddress,
                            @Value("${app.login-limit.period}") Duration period, Clock clock)
    {
        this.maxPerAccount = maxPerAccount;
        this.maxPerAddress = maxPerAddress;
        this.period = period;
        this.clock = clock;
    }

    /** Counts the attempt before the password check, so parallel requests can't slip past the limit. */
    public void beforeLogin(String email, String address)
    {
        if (windows.size() > CLEANUP_SIZE)
        {
            Instant now = clock.instant();
            windows.values().removeIf(window -> !now.isBefore(window.resetAt()));
        }
        count(accountKey(email, address), maxPerAccount, address);
        count(addressKey(address), maxPerAddress, address);
    }

    /** Only failures should count, so a successful login takes its attempt back. */
    public void loginSucceeded(String email, String address)
    {
        windows.remove(accountKey(email, address));
        windows.computeIfPresent(addressKey(address), (key, window) ->
                window.attempts() <= 1 ? null : new Window(window.resetAt(), window.attempts() - 1));
    }

    private void count(String key, int max, String address)
    {
        Instant now = clock.instant();
        Window window = windows.compute(key, (k, old) -> old == null || !now.isBefore(old.resetAt())
                ? new Window(now.plus(period), 1)
                : new Window(old.resetAt(), Math.min(old.attempts(), max) + 1));
        if (window.attempts() > max)
        {
            log.warn("Login blocked, too many attempts from {}", address);
            throw new TooManyLoginAttemptsException(Duration.between(now, window.resetAt()));
        }
    }

    private static String accountKey(String email, String address)
    {
        return "account " + address + " " + email;
    }

    private static String addressKey(String address)
    {
        return "address " + address;
    }
}
