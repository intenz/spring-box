package dev.springbox.catalog.segment;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "categories")
public class CategoryEntity {

    @Id
    private UUID id;

    @Column(name = "segment_id", nullable = false)
    private UUID segmentId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, unique = true, length = 120)
    private String slug;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20) default 'ACTIVE'")
    private CategoryStatus status = CategoryStatus.ACTIVE;

    @Column(name = "created_by_sub", length = 255)
    private String createdBySub;

    protected CategoryEntity() {
    }

    public CategoryEntity(UUID id, UUID segmentId, String name, String slug, int sortOrder) {
        this(id, segmentId, name, slug, sortOrder, CategoryStatus.ACTIVE, null);
    }

    public CategoryEntity(
            UUID id,
            UUID segmentId,
            String name,
            String slug,
            int sortOrder,
            CategoryStatus status,
            String createdBySub
    ) {
        this.id = id;
        this.segmentId = segmentId;
        this.name = name;
        this.slug = slug;
        this.sortOrder = sortOrder;
        this.status = status != null ? status : CategoryStatus.ACTIVE;
        this.createdBySub = createdBySub;
    }

    public UUID getId() {
        return id;
    }

    public UUID getSegmentId() {
        return segmentId;
    }

    public void setSegmentId(UUID segmentId) {
        this.segmentId = segmentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public CategoryStatus getStatus() {
        return status;
    }

    public void setStatus(CategoryStatus status) {
        this.status = status;
    }

    public String getCreatedBySub() {
        return createdBySub;
    }

    public void setCreatedBySub(String createdBySub) {
        this.createdBySub = createdBySub;
    }
}
