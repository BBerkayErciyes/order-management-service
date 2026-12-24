package com.berkay.ordermanagementservice.enums;

public enum PaymentStatus
{
    PENDING,
    PAID,
    /** The order ended before it was paid. */
    VOID,
    /** Money was taken for an order that ended. Paying it back is a manual step. */
    REFUND_DUE
}
