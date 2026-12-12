package dev.springbox.catalog.dto;

import dev.springbox.catalog.segment.CategoryEntity;
import dev.springbox.catalog.segment.CategoryStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

public final class CategoryDtos {

    private CategoryDtos() {
    }

    public record CategoryResource(UUID id, UUID segmentId, String name, String slug, int sortOrder) {
    }

    public record AdminCategoryResource(
            UUID id,
            UUID segmentId,
            String segmentName,
            String name,
            String slug,
            int sortOrder,
            CategoryStatus status,
            String createdBySub
    ) {
        public static AdminCategoryResource from(CategoryEntity entity, String segmentName) {
            return new AdminCategoryResource(
                    entity.getId(),
                    entity.getSegmentId(),
                    segmentName,
                    entity.getName(),
                    entity.getSlug(),
                    entity.getSortOrder(),
                    entity.getStatus(),
                    entity.getCreatedBySub()
            );
        }
    }

    public record SegmentResource(UUID id, String name, String slug, int sortOrder, List<CategoryResource> categories) {
    }

    public record CreateSegmentRequest(
            @NotBlank String name,
            @NotBlank String slug,
            int sortOrder
    ) {
    }

    public record CreateCategoryRequest(
            @NotNull UUID segmentId,
            @NotBlank String name,
            @NotBlank String slug,
            int sortOrder
    ) {
    }

    public record UpdateCategoryRequest(
            UUID segmentId,
            String name,
            String slug,
            Integer sortOrder,
            CategoryStatus status
    ) {
    }

    public record SuggestCategoryRequest(
            @NotNull UUID segmentId,
            @NotBlank String name
    ) {
    }
}
