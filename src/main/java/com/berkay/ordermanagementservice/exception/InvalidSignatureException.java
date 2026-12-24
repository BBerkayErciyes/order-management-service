package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class InvalidSignatureException extends BusinessException
{
    public InvalidSignatureException()
    {
        super(HttpStatus.UNAUTHORIZED, "Invalid signature", "The webhook signature is missing, wrong or too old.");
    }
}
