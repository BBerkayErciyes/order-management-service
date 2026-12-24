package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;
import java.time.Duration;

public class TooManyLoginAttemptsException extends BusinessException
{
    private final long retryAfterSeconds;

    public TooManyLoginAttemptsException(Duration wait)
    {
        super(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts", "Too many login attempts. Try again later.");
        this.retryAfterSeconds = Math.max(1, wait.toSeconds());
    }

    public long getRetryAfterSeconds()
    {
        return retryAfterSeconds;
    }
}
