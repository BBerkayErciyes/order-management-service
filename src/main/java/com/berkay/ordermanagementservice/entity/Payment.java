package com.berkay.ordermanagementservice.entity;

import com.berkay.ordermanagementservice.enums.PaymentStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

/** Part of the order row, so locking the order also locks its payment. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment
{
    @Column(name = "payment_reference")
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_status")
    private PaymentStatus status;

    @Column(name = "payment_due_at")
    private Instant dueAt;

    public Payment(String reference, Instant dueAt)
    {
        this.reference = reference;
        this.dueAt = dueAt;
        this.status = PaymentStatus.PENDING;
    }

    /** Called when the provider took the money. */
    void received(boolean orderIsOpen)
    {
        if (status == PaymentStatus.PENDING && orderIsOpen)
        {
            status = PaymentStatus.PAID;
        }
        else if (status == PaymentStatus.VOID)
        {
            status = PaymentStatus.REFUND_DUE;
        }
    }

    /** Called when the order is cancelled or expires. */
    void orderEnded()
    {
        status = status == PaymentStatus.PAID ? PaymentStatus.REFUND_DUE : PaymentStatus.VOID;
    }
}
