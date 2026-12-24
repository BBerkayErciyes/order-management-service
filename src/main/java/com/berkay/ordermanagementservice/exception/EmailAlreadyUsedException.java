package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class EmailAlreadyUsedException extends BusinessException
{
    public EmailAlreadyUsedException(String message)
    {
        super(HttpStatus.CONFLICT, "Email already in use", message);
    }
}
