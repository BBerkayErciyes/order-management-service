package com.berkay.ordermanagementservice.enums;

import org.springframework.data.domain.Sort;

/** The sort options for products. Each has a matching index; the id makes the order stable across pages. */
public enum ProductSort
{
    OLDEST(Sort.by("id")),
    NEWEST(Sort.by("id").descending()),
    NAME(Sort.by(Sort.Order.by("name").ignoreCase(), Sort.Order.by("id"))),
    PRICE_ASC(Sort.by("price", "id")),
    PRICE_DESC(Sort.by("price", "id").descending());

    private final Sort sort;

    ProductSort(Sort sort)
    {
        this.sort = sort;
    }

    public Sort toSort()
    {
        return sort;
    }
}
