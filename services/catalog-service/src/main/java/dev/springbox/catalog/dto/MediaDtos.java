package dev.springbox.catalog.dto;

import dev.springbox.catalog.product.MediaType;
import dev.springbox.catalog.product.ProductMediaEntity;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public final class MediaDtos {

    private MediaDtos() {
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
}
