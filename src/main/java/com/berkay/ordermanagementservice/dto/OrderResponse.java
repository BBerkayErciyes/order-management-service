package com.berkay.ordermanagementservice.dto;

import com.berkay.ordermanagementservice.entity.Order;
import com.berkay.ordermanagementservice.entity.OrderItem;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, Long customerId, Instant orderDate, OrderStatus status, BigDecimal totalPrice, List<Item> items,
                            PaymentResponse payment)
{
    public record Item(Long productId, String productName, int quantity, BigDecimal unitPrice, BigDecimal lineTotal)
    {
        static Item from(OrderItem item)
        {
            return new Item(item.getProduct().getId(), item.getProductName(), item.getQuantity(), item.getUnitPrice(), item.getLineTotal());
        }
    }

    public static OrderResponse from(Order order)
    {
        return new OrderResponse(order.getId(), order.getCustomer().getId(), order.getOrderDate(), order.getStatus(),
                order.getTotalPrice(), order.getOrderItems().stream().map(Item::from).toList(), PaymentResponse.from(order.getPayment()));
    }
}
