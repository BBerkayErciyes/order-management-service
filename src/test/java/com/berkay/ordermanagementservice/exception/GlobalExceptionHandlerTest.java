package com.berkay.ordermanagementservice.exception;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest
{
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void databaseFailureDuringLoginIsNotReportedAsWrongCredentials()
    {
        var failure = new InternalAuthenticationServiceException("db down", new DataAccessResourceFailureException("db down"));
        assertThat(handler.handleAuthentication(failure).getStatusCode().value()).isEqualTo(500);
        assertThat(handler.handleAuthentication(new BadCredentialsException("x")).getStatusCode().value()).isEqualTo(401);
    }
}
