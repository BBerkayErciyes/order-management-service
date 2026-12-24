package com.berkay.ordermanagementservice.dto;

import com.berkay.ordermanagementservice.entity.OrderStatusChange;
import com.berkay.ordermanagementservice.enums.ActorType;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** changedById is only filled in for admins. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record StatusChangeResponse(OrderStatus from, OrderStatus to, ActorType changedBy, Long changedById, Instant changedAt)
{
    public static StatusChangeResponse from(OrderStatusChange change, boolean forAdmin)
    {
        return new StatusChangeResponse(change.getFromStatus(), change.getToStatus(), change.getChangedBy(),
                forAdmin ? change.getChangedById() : null, change.getChangedAt());
    }
}
