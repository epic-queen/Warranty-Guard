package com.warrantyguard.repository;

import com.warrantyguard.entity.*;
import com.warrantyguard.entity.Enums.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public interface ProductRepository extends JpaRepository<Product, Long> {
    Page<Product> findByNameContainingIgnoreCaseOrCategoryContainingIgnoreCase(String name, String category, Pageable pageable);
    @Query("select distinct p.category from Product p order by p.category")
    List<String> distinctCategories();
}
