package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class IdempotencyKeyReusedException extends BusinessException
{
    public IdempotencyKeyReusedException()
    {
        super(HttpStatus.UNPROCESSABLE_CONTENT, "Idempotency key reused", "This Idempotency-Key was already used for a different order.");
    }
}
