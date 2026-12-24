package com.berkay.ordermanagementservice.exception;

import org.springframework.http.HttpStatus;

/** A broken business rule. The handler turns it into a problem detail with the given status and title. */
public abstract class BusinessException extends RuntimeException
{
    private final HttpStatus status;
    private final String title;

    protected BusinessException(HttpStatus status, String title, String message)
    {
        super(message);
        this.status = status;
        this.title = title;
    }

    public HttpStatus getStatus()
    {
        return status;
    }

    public String getTitle()
    {
        return title;
    }
}
