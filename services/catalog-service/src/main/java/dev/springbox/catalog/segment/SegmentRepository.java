package dev.springbox.catalog.segment;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SegmentRepository extends JpaRepository<SegmentEntity, UUID> {
    List<SegmentEntity> findAllByOrderBySortOrderAscNameAsc();
    boolean existsBySlug(String slug);
    boolean existsByNameIgnoreCase(String name);
}
