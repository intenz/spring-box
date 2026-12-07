package dev.springbox.catalog.product;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID>, ProductRepositoryCustom {

    @Query("""
            SELECT p FROM ProductEntity p
            WHERE p.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.categoryId = :categoryId)
              AND (:segmentId IS NULL OR p.categoryId IN (
                  SELECT c.id FROM CategoryEntity c WHERE c.segmentId = :segmentId
              ))
              AND (:q = '' OR LOWER(p.title) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY p.createdAt DESC
            """)
    Page<ProductEntity> searchActive(
            @Param("categoryId") UUID categoryId,
            @Param("segmentId") UUID segmentId,
            @Param("q") String query,
            Pageable pageable
    );

    List<ProductEntity> findBySellerSubOrderByCreatedAtDesc(String sellerSub);

    boolean existsByCategoryId(UUID categoryId);

    @Modifying
    @Query("UPDATE ProductEntity p SET p.stockQuantity = p.stockQuantity - :qty WHERE p.id = :id AND p.stockQuantity >= :qty AND p.status = :activeStatus")
    int decrementStockIfAvailable(@Param("id") UUID id, @Param("qty") int qty, @Param("activeStatus") ProductStatus activeStatus);

    @Modifying
    @Query("UPDATE ProductEntity p SET p.stockQuantity = p.stockQuantity + :qty WHERE p.id = :id")
    int incrementStock(@Param("id") UUID id, @Param("qty") int qty);
}
