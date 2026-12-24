package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class InsufficientStockException extends BusinessException
{
    public InsufficientStockException(String message)
    {
        super(HttpStatus.CONFLICT, "Insufficient stock", message);
    }
}
