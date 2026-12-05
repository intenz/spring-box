package dev.springbox.catalog.product;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductMediaRepository extends JpaRepository<ProductMediaEntity, UUID> {
    List<ProductMediaEntity> findByProductIdOrderByMainDescSortOrderAsc(UUID productId);
    List<ProductMediaEntity> findByProductIdInOrderByMainDescSortOrderAsc(Collection<UUID> productIds);
}
