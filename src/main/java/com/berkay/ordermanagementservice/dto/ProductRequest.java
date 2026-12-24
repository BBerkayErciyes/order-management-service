package com.berkay.ordermanagementservice.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank @Size(max = 255) String name,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal price,
        @NotNull @PositiveOrZero @Max(1_000_000) Integer stockQuantity,
        Long categoryId)
{
}
