package com.berkay.ordermanagementservice.dto;

import com.berkay.ordermanagementservice.entity.Category;

public record CategoryResponse(Long id, String name)
{
    /** Null for a product without a category. */
    public static CategoryResponse from(Category category)
    {
        return category == null ? null : new CategoryResponse(category.getId(), category.getName());
    }
}
