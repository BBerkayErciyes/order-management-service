package com.berkay.ordermanagementservice.dto;

import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Filters that are left out don't apply. */
public record ProductFilter(
        Long categoryId,
        @Size(max = 255) String name,
        @PositiveOrZero BigDecimal minPrice,
        @PositiveOrZero BigDecimal maxPrice,
        Boolean inStock)
{
    public static ProductFilter byName(String name)
    {
        return new ProductFilter(null, name, null, null, null);
    }
}
