package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.exception.TooManyLoginAttemptsException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.util.function.Function;

/** Limits failed logins per account and address, and per address over all accounts. */
@Component
public class LoginRateLimiter
{
    private static final Logger log = LoggerFactory.getLogger(LoginRateLimiter.class);

    private final int maxPerAccount;
    private final int maxPerAddress;
    private final Duration period;
    private final LoginAttemptStore shared;
    private final LoginAttemptStore fallback;
    private final AppMetrics metrics;

    LoginRateLimiter(@Value("${app.login-limit.per-account}") int maxPerAccount,
                     @Value("${app.login-limit.per-address}") int maxPerAddress,
                     @Value("${app.login-limit.period}") Duration period,
                     @Qualifier("redisLoginAttemptStore") LoginAttemptStore shared,
                     @Qualifier("inMemoryLoginAttemptStore") LoginAttemptStore fallback, AppMetrics metrics)
    {
        this.metrics = metrics;
        this.maxPerAccount = maxPerAccount;
        this.maxPerAddress = maxPerAddress;
        this.period = period;
        this.shared = shared;
        this.fallback = fallback;
    }

    /** Counts the attempt before the password check, so parallel requests can't slip past the limit. */
    public void beforeLogin(String email, String address)
    {
        count(accountKey(email, address), maxPerAccount, address);
        count(addressKey(address), maxPerAddress, address);
    }

    /** Only failures should count, so a successful login takes its attempt back. */
    public void loginSucceeded(String email, String address)
    {
        withStore(store ->
        {
            store.clear(accountKey(email, address));
            store.takeBack(addressKey(address));
            return null;
        });
    }

    private void count(String key, int max, String address)
    {
        LoginAttemptStore.Attempts attempts = withStore(store -> store.add(key, period));
        if (attempts.count() > max)
        {
            log.warn("Login blocked, too many attempts from {}", address);
            metrics.login(AppMetrics.Login.BLOCKED);
            throw new TooManyLoginAttemptsException(attempts.remaining());
        }
    }

    private <T> T withStore(Function<LoginAttemptStore, T> action)
    {
        try
        {
            return action.apply(shared);
        }
        catch (DataAccessException e)
        {
            log.warn("Redis is not available, counting logins in memory: {}", e.getMessage());
            return action.apply(fallback);
        }
    }

    private static String accountKey(String email, String address)
    {
        return "login:account:" + address + ":" + email;
    }

    private static String addressKey(String address)
    {
        return "login:address:" + address;
    }
}
