package com.berkay.ordermanagementservice.enums;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import java.util.Map;
import java.util.Set;

import static com.berkay.ordermanagementservice.enums.OrderStatus.*;
import static org.assertj.core.api.Assertions.assertThat;

class OrderStatusTest
{
    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = Map.of(
            NEW, Set.of(PAID, CANCELLED, EXPIRED),
            PAID, Set.of(APPROVED, CANCELLED),
            APPROVED, Set.of(SHIPPED, CANCELLED),
            SHIPPED, Set.of(DELIVERED),
            DELIVERED, Set.of(),
            CANCELLED, Set.of(),
            EXPIRED, Set.of());

    @ParameterizedTest
    @EnumSource
    void allowsOnlyTheListedChanges(OrderStatus from)
    {
        for (OrderStatus to : OrderStatus.values())
        {
            assertThat(from.canChangeTo(to)).as("%s -> %s", from, to).isEqualTo(ALLOWED.get(from).contains(to));
        }
    }
}
