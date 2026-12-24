package com.berkay.ordermanagementservice.repository;

import com.berkay.ordermanagementservice.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product>
{
    Optional<Product> findByIdAndActiveTrue(Long id);

    boolean existsByCategoryIdAndActiveTrue(Long categoryId);

    @Modifying
    @Query("update Product p set p.category = null where p.category.id = :categoryId and p.active = false")
    void clearCategoryOfDeletedProducts(Long categoryId);

    /** Locks the rows until the transaction ends. The fixed order prevents deadlocks between callers. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id in :ids order by p.id")
    List<Product> findAllByIdForUpdate(Collection<Long> ids);
}
