package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.CategoryRequest;
import com.berkay.ordermanagementservice.dto.CategoryResponse;
import com.berkay.ordermanagementservice.entity.Category;
import com.berkay.ordermanagementservice.exception.CategoryConflictException;
import com.berkay.ordermanagementservice.exception.NotFoundException;
import com.berkay.ordermanagementservice.repository.CategoryRepository;
import com.berkay.ordermanagementservice.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class CategoryService
{
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductCache productCache;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository, ProductCache productCache)
    {
        this.productCache = productCache;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> getCategories()
    {
        return categoryRepository.findAllSortedByName().stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request)
    {
        requireFreeName(request.name(), null);
        return CategoryResponse.from(categoryRepository.save(new Category(request.name())));
    }

    @Transactional
    public CategoryResponse renameCategory(Long id, CategoryRequest request)
    {
        Category category = find(id);
        requireFreeName(request.name(), id);
        category.setName(request.name());
        // Cached products contain the name
        productCache.clearAfterCommit();
        return CategoryResponse.from(category);
    }

    /** Deleted products give up their category, products on sale block the delete. */
    @Transactional
    public void deleteCategory(Long id)
    {
        Category category = find(id);
        if (productRepository.existsByCategoryIdAndActiveTrue(id))
        {
            throw new CategoryConflictException("Category " + id + " still has products.");
        }
        productRepository.clearCategoryOfDeletedProducts(id);
        categoryRepository.delete(category);
    }

    private void requireFreeName(String name, Long ownId)
    {
        categoryRepository.findByNameIgnoreCase(name).filter(other -> !other.getId().equals(ownId)).ifPresent(other ->
        {
            throw new CategoryConflictException("There is already a category with this name.");
        });
    }

    private Category find(Long id)
    {
        return categoryRepository.findById(id).orElseThrow(() -> new NotFoundException("Category " + id + " not found."));
    }
}
