package dev.springbox.catalog.segment;

import dev.springbox.catalog.product.ProductStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {
    List<CategoryEntity> findBySegmentIdOrderBySortOrderAscNameAsc(UUID segmentId);
    List<CategoryEntity> findByStatusOrderBySortOrderAscNameAsc(CategoryStatus status);

    @Query("""
            SELECT c FROM CategoryEntity c
            WHERE c.status = :status
              AND EXISTS (
                  SELECT 1 FROM ProductEntity p
                  WHERE p.categoryId = c.id AND p.status = :productStatus
              )
            ORDER BY c.sortOrder ASC, c.name ASC
            """)
    List<CategoryEntity> findActiveWithProducts(
            @Param("status") CategoryStatus status,
            @Param("productStatus") ProductStatus productStatus
    );

    List<CategoryEntity> findAllByOrderBySortOrderAscNameAsc();
    boolean existsBySlug(String slug);
    boolean existsBySlugAndIdNot(String slug, UUID id);
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);
}
