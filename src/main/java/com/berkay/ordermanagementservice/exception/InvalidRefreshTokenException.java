package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class InvalidRefreshTokenException extends BusinessException
{
    public InvalidRefreshTokenException()
    {
        super(HttpStatus.UNAUTHORIZED, "Unauthorized", "The refresh token is invalid or expired. Log in again.");
    }
}
