package com.berkay.ordermanagementservice.entity;

import com.berkay.ordermanagementservice.enums.ActorType;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Entity
@Table(name="order_status_changes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderStatusChange
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    /** Null for the first entry, when the order was placed. */
    @Enumerated(EnumType.STRING)
    private OrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    private OrderStatus toStatus;

    @Enumerated(EnumType.STRING)
    private ActorType changedBy;
    private Long changedById;
    private Instant changedAt;

    OrderStatusChange(Order order, OrderStatus fromStatus, OrderStatus toStatus, Actor actor)
    {
        this.order = order;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = actor.type();
        this.changedById = actor.customerId();
        this.changedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
