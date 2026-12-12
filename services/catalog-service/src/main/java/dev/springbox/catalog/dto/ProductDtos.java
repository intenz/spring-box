package dev.springbox.catalog.dto;

import dev.springbox.catalog.dto.MediaDtos.ProductMediaResource;
import dev.springbox.catalog.product.ProductEntity;
import dev.springbox.catalog.product.ProductMediaEntity;
import dev.springbox.catalog.product.ProductStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ProductDtos {

    private ProductDtos() {
    }

    public record ProductSearchFilter(
            String q,
            UUID categoryId,
            UUID segmentId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            String sort,
            String cursor,
            Integer limit
    ) {
        public ProductSearchFilter {
            if (sort == null || sort.isBlank()) {
                sort = "newest";
            }
            if (limit == null) {
                limit = 20;
            }
        }

        public int effectiveLimit() {
            return limit != null ? limit : 20;
        }
    }

    public record CursorPageResponse<T>(List<T> items, String nextCursor, boolean hasNext) {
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

    public record CreateProductRequest(
            @NotNull UUID categoryId,
            @NotBlank String title,
            String description,
            @NotNull @DecimalMin("0.0") BigDecimal price,
            @Min(0) int stockQuantity,
            Map<String, String> attributes
    ) {
    }

    public record UpdateProductRequest(
            UUID categoryId,
            String title,
            String description,
            @DecimalMin("0.0") BigDecimal price,
            @Min(0) Integer stockQuantity,
            Map<String, String> attributes,
            ProductStatus status
    ) {
    }
}
