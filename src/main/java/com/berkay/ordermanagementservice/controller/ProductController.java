package com.berkay.ordermanagementservice.controller;

import com.berkay.ordermanagementservice.dto.PageResponse;
import com.berkay.ordermanagementservice.dto.ProductFilter;
import com.berkay.ordermanagementservice.dto.ProductRequest;
import com.berkay.ordermanagementservice.dto.ProductResponse;
import com.berkay.ordermanagementservice.dto.ProductUpdateRequest;
import com.berkay.ordermanagementservice.enums.ProductSort;
import com.berkay.ordermanagementservice.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/products")
public class ProductController
{
    private final ProductService productService;

    public ProductController(ProductService productService)
    {
        this.productService = productService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody ProductRequest request)
    {
        ProductResponse product = productService.createProduct(request);
        return ResponseEntity.created(URI.create("/api/products/" + product.id())).body(product);
    }

    @GetMapping
    public PageResponse<ProductResponse> getProducts(@Valid @ParameterObject ProductFilter filter,
                                                     @RequestParam(defaultValue = "OLDEST") ProductSort sort,
                                                     @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
                                                     @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size)
    {
        return productService.getProducts(filter, sort, page, size);
    }

    @GetMapping("/search")
    public PageResponse<ProductResponse> searchProducts(@RequestParam String name,
                                                        @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
                                                        @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size)
    {
        return productService.getProducts(ProductFilter.byName(name), ProductSort.OLDEST, page, size);
    }

    @GetMapping("/{id}")
    public ProductResponse getProduct(@PathVariable Long id)
    {
        return productService.getProduct(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductResponse updateProduct(@PathVariable Long id, @Valid @RequestBody ProductUpdateRequest request)
    {
        return productService.updateProduct(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable Long id)
    {
        productService.deleteProduct(id);
    }
}
