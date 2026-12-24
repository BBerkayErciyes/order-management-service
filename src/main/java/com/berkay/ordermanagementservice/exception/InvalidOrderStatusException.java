package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class InvalidOrderStatusException extends BusinessException
{
    public InvalidOrderStatusException(String message)
    {
        super(HttpStatus.CONFLICT, "Invalid order status", message);
    }
}
