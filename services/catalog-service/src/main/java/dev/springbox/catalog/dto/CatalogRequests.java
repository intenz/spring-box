package dev.springbox.catalog.dto;

import dev.springbox.catalog.product.MediaType;
import dev.springbox.catalog.product.ProductStatus;
import dev.springbox.catalog.segment.CategoryStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CatalogRequests {

    private CatalogRequests() {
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

    public record PresignMediaRequest(
            @NotBlank String fileName,
            @NotBlank String contentType,
            @NotNull MediaType mediaType
    ) {
    }

    public record AttachMediaRequest(
            @NotBlank String s3Key,
            @NotBlank String url,
            @NotNull MediaType mediaType,
            boolean isMain,
            int sortOrder
    ) {
    }

    public record StockAdjustmentItem(
            @NotNull UUID productId,
            @Min(1) int quantity
    ) {
    }

    public record StockAdjustmentRequest(
            @NotEmpty List<@Valid StockAdjustmentItem> items
    ) {
    }
}
