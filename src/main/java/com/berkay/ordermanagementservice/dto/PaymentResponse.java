package com.berkay.ordermanagementservice.dto;

import com.berkay.ordermanagementservice.entity.Payment;
import com.berkay.ordermanagementservice.enums.PaymentStatus;
import java.time.Instant;

public record PaymentResponse(String reference, PaymentStatus status, Instant dueAt)
{
    /** Null for orders from before payments existed. */
    static PaymentResponse from(Payment payment)
    {
        return payment == null ? null : new PaymentResponse(payment.getReference(), payment.getStatus(), payment.getDueAt());
    }
}
