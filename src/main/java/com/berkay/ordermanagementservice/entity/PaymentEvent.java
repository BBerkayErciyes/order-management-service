package com.berkay.ordermanagementservice.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** A processed webhook. Its id comes from the provider and stops the same event from counting twice. */
@Entity
@Table(name="payment_events")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PaymentEvent
{
    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;
    private String type;
    private Instant receivedAt;

    public PaymentEvent(String id, Order order, String type)
    {
        this.id = id;
        this.order = order;
        this.type = type;
        this.receivedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
