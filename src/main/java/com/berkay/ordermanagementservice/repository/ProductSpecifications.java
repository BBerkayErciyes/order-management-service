package com.berkay.ordermanagementservice.repository;

import com.berkay.ordermanagementservice.dto.ProductFilter;
import com.berkay.ordermanagementservice.entity.Product;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ProductSpecifications
{
    private static final char ESCAPE = '\\';

    private ProductSpecifications()
    {
    }

    public static Specification<Product> activeAndMatching(ProductFilter filter)
    {
        return (product, query, cb) ->
        {
            List<Predicate> conditions = new ArrayList<>();
            conditions.add(cb.isTrue(product.get("active")));
            if (filter.categoryId() != null)
            {
                conditions.add(cb.equal(product.get("category").get("id"), filter.categoryId()));
            }
            if (filter.name() != null && !filter.name().isBlank())
            {
                String pattern = "%" + escape(filter.name().toLowerCase(Locale.ROOT)) + "%";
                conditions.add(cb.like(cb.lower(product.get("name")), pattern, ESCAPE));
            }
            if (filter.minPrice() != null)
            {
                conditions.add(cb.greaterThanOrEqualTo(product.get("price"), filter.minPrice()));
            }
            if (filter.maxPrice() != null)
            {
                conditions.add(cb.lessThanOrEqualTo(product.get("price"), filter.maxPrice()));
            }
            if (filter.inStock() != null)
            {
                conditions.add(filter.inStock()
                        ? cb.greaterThan(product.get("stockQuantity"), 0)
                        : cb.equal(product.get("stockQuantity"), 0));
            }
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }

    /** Makes % and _ in the search text match themselves. */
    private static String escape(String text)
    {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
