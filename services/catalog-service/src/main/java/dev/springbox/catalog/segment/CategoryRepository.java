package dev.springbox.catalog.segment;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {
    List<CategoryEntity> findBySegmentIdOrderBySortOrderAscNameAsc(UUID segmentId);
    List<CategoryEntity> findAllByOrderBySortOrderAscNameAsc();
}
