package com.berkay.ordermanagementservice.enums;

public enum OrderStatus
{
    NEW,
    APPROVED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean canChangeTo(OrderStatus next)
    {
        return switch (this)
        {
            case NEW -> next == APPROVED || next == CANCELLED;
            case APPROVED -> next == SHIPPED || next == CANCELLED;
            case SHIPPED -> next == DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
    }
}
