package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

public class CategoryConflictException extends BusinessException
{
    public CategoryConflictException(String message)
    {
        super(HttpStatus.CONFLICT, "Category conflict", message);
    }
}
