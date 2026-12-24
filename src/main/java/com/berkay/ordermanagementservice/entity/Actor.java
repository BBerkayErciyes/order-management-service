package com.berkay.ordermanagementservice.entity;

import com.berkay.ordermanagementservice.enums.ActorType;

/** Who changed an order. The id is null when it wasn't a person. */
public record Actor(ActorType type, Long customerId)
{
    public static final Actor SYSTEM = new Actor(ActorType.SYSTEM, null);
    public static final Actor PAYMENT_PROVIDER = new Actor(ActorType.PAYMENT_PROVIDER, null);

    public static Actor customer(Customer customer)
    {
        return new Actor(ActorType.CUSTOMER, customer.getId());
    }

    public static Actor admin(Customer admin)
    {
        return new Actor(ActorType.ADMIN, admin.getId());
    }
}
