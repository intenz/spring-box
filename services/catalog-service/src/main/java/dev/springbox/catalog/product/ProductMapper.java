package dev.springbox.catalog.product;

import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.media.MediaStorageService;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class ProductMapper {

    private final ProductMediaRepository mediaRepository;
    private final MediaStorageService mediaStorageService;
    private final ObjectMapper objectMapper;

    public ProductMapper(
            ProductMediaRepository mediaRepository,
            MediaStorageService mediaStorageService,
            ObjectMapper objectMapper
    ) {
        this.mediaRepository = mediaRepository;
        this.mediaStorageService = mediaStorageService;
        this.objectMapper = objectMapper;
    }

    public List<ProductResource> toProductResourceList(List<ProductEntity> products) {
        List<UUID> ids = products.stream().map(ProductEntity::getId).toList();
        Map<UUID, List<ProductMediaEntity>> mediaByProduct = ids.isEmpty()
                ? Map.of()
                : mediaRepository.findByProductIdInOrderByMainDescSortOrderAsc(ids)
                        .stream()
                        .collect(Collectors.groupingBy(ProductMediaEntity::getProductId));
        return products.stream()
                .map(p -> toProductResourceWithResolvedMedia(p, mediaByProduct.getOrDefault(p.getId(), List.of())))
                .toList();
    }

    public ProductResource toProductResourceWithResolvedMedia(ProductEntity product, List<ProductMediaEntity> media) {
        return ProductResource.from(product, parseAttributes(product.getAttributesJson()), resolveMediaUrls(media));
    }

    public ProductResource toProductResource(ProductEntity product, List<ProductMediaEntity> media) {
        return ProductResource.from(product, parseAttributes(product.getAttributesJson()), media);
    }

    public Map<String, String> parseAttributes(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    public String serializeAttributes(Map<String, String> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(attributes);
        } catch (Exception e) {
            return "{}";
        }
    }

    private List<ProductMediaEntity> resolveMediaUrls(List<ProductMediaEntity> media) {
        return media.stream()
                .map(m -> new ProductMediaEntity(
                        m.getId(),
                        m.getProductId(),
                        m.getS3Key(),
                        mediaStorageService.resolveReadUrl(m.getS3Key(), m.getUrl()),
                        m.getMediaType(),
                        m.isMain(),
                        m.getSortOrder()
                ))
                .toList();
    }
}
