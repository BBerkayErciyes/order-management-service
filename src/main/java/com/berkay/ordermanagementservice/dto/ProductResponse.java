package com.berkay.ordermanagementservice.dto;

import com.berkay.ordermanagementservice.entity.Product;
import java.math.BigDecimal;

public record ProductResponse(Long id, String name, BigDecimal price, int stockQuantity, CategoryResponse category)
{
    public static ProductResponse from(Product product)
    {
        return new ProductResponse(product.getId(), product.getName(), product.getPrice(), product.getStockQuantity(),
                CategoryResponse.from(product.getCategory()));
    }
}
