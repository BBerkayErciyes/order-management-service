package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.PageResponse;
import com.berkay.ordermanagementservice.dto.ProductFilter;
import com.berkay.ordermanagementservice.dto.ProductRequest;
import com.berkay.ordermanagementservice.dto.ProductResponse;
import com.berkay.ordermanagementservice.dto.ProductUpdateRequest;
import com.berkay.ordermanagementservice.entity.Category;
import com.berkay.ordermanagementservice.entity.Product;
import com.berkay.ordermanagementservice.enums.ProductSort;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.CategoryRepository;
import com.berkay.ordermanagementservice.repository.ProductRepository;
import com.berkay.ordermanagementservice.repository.ProductSpecifications;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class ProductService
{
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductCache productCache;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository, ProductCache productCache)
    {
        this.productCache = productCache;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> getProducts(ProductFilter filter, ProductSort sort, int page, int size)
    {
        return PageResponse.from(productRepository
                .findAll(ProductSpecifications.activeAndMatching(filter), PageRequest.of(page, size, sort.toSort()))
                .map(ProductResponse::from));
    }

    @Cacheable(ProductCache.NAME)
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
        product.setCategory(findCategory(request.categoryId()));
        product.setStockQuantity(request.stockQuantity());
        return ProductResponse.from(productRepository.save(product));
    }

    @Transactional
    public ProductResponse updateProduct(Long id, ProductUpdateRequest request)
    {
        Product product = lockActive(id);
        product.setName(request.name());
        product.setPrice(request.price());
        product.setCategory(findCategory(request.categoryId()));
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

    /** For changing a product. Takes the same row lock as ordering, so an edit can't overwrite a stock change made by an order in progress. */
    private Product lockActive(Long id)
    {
        productCache.evictAfterCommit(List.of(id));
        return productRepository.findAllByIdForUpdate(List.of(id)).stream()
                .filter(Product::isActive)
                .findFirst()
                .orElseThrow(() -> notFound(id));
    }

    private Category findCategory(Long id)
    {
        return id == null ? null : categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Category " + id + " not found."));
    }

    private static NotFoundException notFound(Long id)
    {
        return new NotFoundException("Product " + id + " not found.");
    }
}
