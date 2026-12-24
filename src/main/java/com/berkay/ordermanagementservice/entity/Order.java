package com.berkay.ordermanagementservice.entity;

import com.berkay.ordermanagementservice.enums.OrderStatus;
import com.berkay.ordermanagementservice.exception.InvalidOrderStatusException;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Entity
@Table(name="orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Instant orderDate;

    @Column(precision = 19, scale = 2)
    private BigDecimal totalPrice;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    /** Sent by the client to make retries safe. Null if it didn't send one. */
    private String idempotencyKey;

    @Embedded
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<OrderItem> orderItems = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<OrderStatusChange> statusChanges = new ArrayList<>();

    public Order(Customer customer, String idempotencyKey, Payment payment)
    {
        this.payment = payment;
        this.idempotencyKey = idempotencyKey;
        this.customer = customer;
        // PostgreSQL stores microseconds
        this.orderDate = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.status = OrderStatus.NEW;
        this.totalPrice = BigDecimal.ZERO;
        statusChanges.add(new OrderStatusChange(this, null, status, Actor.customer(customer)));
    }

    public void addItem(Product product, int quantity)
    {
        OrderItem item = new OrderItem(this, product, quantity);
        orderItems.add(item);
        totalPrice = totalPrice.add(item.getLineTotal());
    }

    /** Quantity per product id. */
    public Map<Long, Integer> getQuantities()
    {
        return orderItems.stream().collect(Collectors.toMap(item -> item.getProduct().getId(), OrderItem::getQuantity, Integer::sum));
    }

    public void changeStatus(OrderStatus next, Actor actor)
    {
        if (!status.canChangeTo(next))
        {
            throw new InvalidOrderStatusException("Order " + id + " is " + status + " and can't change to " + next + ".");
        }
        statusChanges.add(new OrderStatusChange(this, status, next, actor));
        status = next;
        if (next.returnsStock() && payment != null)
        {
            payment.orderEnded();
        }
    }

    /** Pays an open order. For an order that has ended, only the payment changes. */
    public void paymentReceived()
    {
        boolean open = status == OrderStatus.NEW;
        payment.received(open);
        if (open)
        {
            changeStatus(OrderStatus.PAID, Actor.PAYMENT_PROVIDER);
        }
    }
}
