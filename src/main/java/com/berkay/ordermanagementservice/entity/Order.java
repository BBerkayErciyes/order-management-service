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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<OrderItem> orderItems = new ArrayList<>();

    public Order(Customer customer)
    {
        this.customer = customer;
        // PostgreSQL stores microseconds
        this.orderDate = Instant.now().truncatedTo(ChronoUnit.MICROS);
        this.status = OrderStatus.NEW;
        this.totalPrice = BigDecimal.ZERO;
    }

    public void addItem(Product product, int quantity)
    {
        OrderItem item = new OrderItem(this, product, quantity);
        orderItems.add(item);
        totalPrice = totalPrice.add(item.getLineTotal());
    }

    public void changeStatus(OrderStatus next)
    {
        if (!status.canChangeTo(next))
        {
            throw new InvalidOrderStatusException("Order " + id + " is " + status + " and can't change to " + next + ".");
        }
        status = next;
    }
}
