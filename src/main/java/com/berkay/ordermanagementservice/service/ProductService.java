package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.PageResponse;
import com.berkay.ordermanagementservice.dto.ProductRequest;
import com.berkay.ordermanagementservice.dto.ProductResponse;
import com.berkay.ordermanagementservice.dto.ProductUpdateRequest;
import com.berkay.ordermanagementservice.entity.Product;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.ProductRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class ProductService
{
    private static final Sort BY_ID = Sort.by("id");

    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository)
    {
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> getProducts(int page, int size)
    {
        return PageResponse.from(productRepository.findByActiveTrue(PageRequest.of(page, size, BY_ID)).map(ProductResponse::from));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> searchProducts(String name, int page, int size)
    {
        return PageResponse.from(productRepository
                .findByActiveTrueAndNameContainingIgnoreCase(name, PageRequest.of(page, size, BY_ID)).map(ProductResponse::from));
    }

    @Transactional(readOnly = true)
    public ProductResponse getProduct(Long id)
    {
        return ProductResponse.from(productRepository.findByIdAndActiveTrue(id).orElseThrow(() -> notFound(id)));
    }

    @Transactional
    public ProductResponse createProduct(ProductRequest request)
    {
        Product product = new Product();
        product.setName(request.name());
        product.setPrice(request.price());
        product.setStockQuantity(request.stockQuantity());
        return ProductResponse.from(productRepository.save(product));
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductUpdateRequest request)
    {
        Product product = lockActive(id);
        product.setName(request.name());
        product.setPrice(request.price());
        if (request.stockQuantity() != null)
        {
            product.setStockQuantity(request.stockQuantity());
        }
        return ProductResponse.from(product);
    }

    @Transactional
    public void deleteProduct(Long id)
    {
        lockActive(id).setActive(false);
    }

    /** Takes the same row lock as ordering, so an edit can't overwrite a stock change made by an order in progress. */
    private Product lockActive(Long id)
    {
        return productRepository.findAllByIdForUpdate(List.of(id)).stream()
                .filter(Product::isActive)
                .findFirst()
                .orElseThrow(() -> notFound(id));
    }

    private static NotFoundException notFound(Long id)
    {
        return new NotFoundException("Product " + id + " not found.");
    }
}
