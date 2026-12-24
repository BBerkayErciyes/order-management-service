package com.berkay.ordermanagementservice.repository;

import com.berkay.ordermanagementservice.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long>
{
    @Query("select c from Category c order by lower(c.name)")
    List<Category> findAllSortedByName();

    Optional<Category> findByNameIgnoreCase(String name);
}
