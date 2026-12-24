package com.berkay.ordermanagementservice.service;

import java.time.Duration;

/** Counts attempts per key. A count starts over when its period ends. */
interface LoginAttemptStore
{
    record Attempts(long count, Duration remaining)
    {
    }

    /** Adds one attempt and returns the new count. */
    Attempts add(String key, Duration period);

    void takeBack(String key);

    void clear(String key);
}
