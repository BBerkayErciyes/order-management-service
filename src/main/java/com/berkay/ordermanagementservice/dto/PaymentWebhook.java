package com.berkay.ordermanagementservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** What the provider sends. The id is the same when it sends an event again. */
public record PaymentWebhook(
        @NotBlank @Size(max = 100) String id,
        @NotBlank @Size(max = 50) String type,
        @NotBlank @Size(max = 100) String reference,
        @NotNull BigDecimal amount)
{
    public static final String SUCCEEDED = "payment.succeeded";
    public static final String FAILED = "payment.failed";
}
