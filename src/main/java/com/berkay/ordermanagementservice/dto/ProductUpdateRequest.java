package com.berkay.ordermanagementservice.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

/** Leave stockQuantity out to keep the current stock. Leaving categoryId out removes the category. */
public record ProductUpdateRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal price,
        @PositiveOrZero @Max(1_000_000) Integer stockQuantity,
        Long categoryId)
{
}
