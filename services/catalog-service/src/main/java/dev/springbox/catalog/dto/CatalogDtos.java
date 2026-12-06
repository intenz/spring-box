package dev.springbox.catalog.dto;

import dev.springbox.catalog.product.MediaType;
import dev.springbox.catalog.product.ProductEntity;
import dev.springbox.catalog.product.ProductMediaEntity;
import dev.springbox.catalog.product.ProductStatus;
import dev.springbox.catalog.segment.CategoryEntity;
import dev.springbox.catalog.segment.CategoryStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CatalogDtos {

    private CatalogDtos() {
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

    public record CursorPageResponse<T>(List<T> items, String nextCursor, boolean hasNext) {
    }

    public record ProductMediaResource(UUID id, String s3Key, String url, MediaType mediaType, boolean isMain, int sortOrder) {
        public static ProductMediaResource from(ProductMediaEntity entity) {
            return new ProductMediaResource(
                    entity.getId(),
                    entity.getS3Key(),
                    entity.getUrl(),
                    entity.getMediaType(),
                    entity.isMain(),
                    entity.getSortOrder()
            );
        }
    }

    public record ProductResource(
            UUID id,
            String sellerSub,
            UUID categoryId,
            String title,
            String slug,
            String description,
            BigDecimal price,
            String currency,
            int stockQuantity,
            Map<String, String> attributes,
            ProductStatus status,
            List<ProductMediaResource> media,
            Instant createdAt
    ) {
        public static ProductResource from(
                ProductEntity entity,
                Map<String, String> attributes,
                List<ProductMediaEntity> mediaEntities
        ) {
            return new ProductResource(
                    entity.getId(),
                    entity.getSellerSub(),
                    entity.getCategoryId(),
                    entity.getTitle(),
                    entity.getSlug(),
                    entity.getDescription(),
                    entity.getPrice(),
                    entity.getCurrency(),
                    entity.getStockQuantity(),
                    attributes,
                    entity.getStatus(),
                    mediaEntities.stream().map(ProductMediaResource::from).toList(),
                    entity.getCreatedAt()
            );
        }
    }
}
