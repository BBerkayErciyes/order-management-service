package com.berkay.ordermanagementservice.entity;

import com.berkay.ordermanagementservice.exception.InsufficientStockException;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;

@Entity
@Table(name="products")
@Getter
@Setter
@NoArgsConstructor
public class Product
{
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;

    @Column(precision = 19, scale = 2)
    private BigDecimal price;
    private int stockQuantity;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id")
    private Category category;

    /** False once deleted. The row stays because old orders refer to it. */
    private boolean active = true;

    public void removeStock(int quantity)
    {
        if (quantity > stockQuantity)
        {
            throw new InsufficientStockException("Product " + id + " has " + stockQuantity + " in stock, " + quantity + " requested.");
        }
        stockQuantity -= quantity;
    }

    public void addStock(int quantity)
    {
        stockQuantity = Math.addExact(stockQuantity, quantity);
    }
}
