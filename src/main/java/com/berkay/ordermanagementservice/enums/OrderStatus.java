package com.berkay.ordermanagementservice.enums;

public enum OrderStatus
{
    NEW,
    PAID,
    APPROVED,
    SHIPPED,
    DELIVERED,
    CANCELLED,
    EXPIRED;

    public boolean canChangeTo(OrderStatus next)
    {
        return switch (this)
        {
            case NEW -> next == PAID || next == CANCELLED || next == EXPIRED;
            case PAID -> next == APPROVED || next == CANCELLED;
            case APPROVED -> next == SHIPPED || next == CANCELLED;
            case SHIPPED -> next == DELIVERED;
            case DELIVERED, CANCELLED, EXPIRED -> false;
        };
    }

    /** The goods won't be sent, so they go back on sale. */
    public boolean returnsStock()
    {
        return this == CANCELLED || this == EXPIRED;
    }

    /** PAID and EXPIRED depend on the payment, nobody can set them by hand. */
    public boolean canBeSetByAdmin()
    {
        return this != PAID && this != EXPIRED;
    }
}
