package com.berkay.ordermanagementservice.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record OrderRequest(@NotEmpty @Size(max = 50) List<@NotNull @Valid Item> items)
{
    public record Item(@NotNull Long productId, @NotNull @Min(1) @Max(1000) Integer quantity)
    {
    }
}
