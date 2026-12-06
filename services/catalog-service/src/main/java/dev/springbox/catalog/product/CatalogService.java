package dev.springbox.catalog.product;

import dev.springbox.catalog.dto.CatalogDtos.CategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.CursorPageResponse;
import dev.springbox.catalog.dto.CatalogDtos.ProductMediaResource;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.dto.CatalogRequests.AttachMediaRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateProductRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateSegmentRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateProductRequest;
import dev.springbox.catalog.media.MediaStorageService;
import dev.springbox.catalog.segment.CategoryEntity;
import dev.springbox.catalog.segment.CategoryRepository;
import dev.springbox.catalog.segment.SegmentEntity;
import dev.springbox.catalog.segment.SegmentRepository;
import dev.springbox.catalog.product.ProductRepositoryCustom.ProductSlice;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class CatalogService {

    private final SegmentRepository segmentRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductMediaRepository mediaRepository;
    private final MediaStorageService mediaStorageService;
    private final ObjectMapper objectMapper;

    public CatalogService(
            SegmentRepository segmentRepository,
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            ProductMediaRepository mediaRepository,
            MediaStorageService mediaStorageService,
            ObjectMapper objectMapper
    ) {
        this.segmentRepository = segmentRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.mediaRepository = mediaRepository;
        this.mediaStorageService = mediaStorageService;
        this.objectMapper = objectMapper;
    }

    @Cacheable("catalog:segments")
    @Transactional(readOnly = true)
    public List<SegmentResource> listSegmentsWithCategories() {
        List<SegmentEntity> segments = segmentRepository.findAllByOrderBySortOrderAscNameAsc();
        Map<UUID, List<CategoryResource>> categoriesBySegment = categoryRepository
                .findAllByOrderBySortOrderAscNameAsc()
                .stream()
                .map(c -> new CategoryResource(c.getId(), c.getSegmentId(), c.getName(), c.getSlug(), c.getSortOrder()))
                .collect(Collectors.groupingBy(CategoryResource::segmentId));

        return segments.stream()
                .map(s -> new SegmentResource(
                        s.getId(),
                        s.getName(),
                        s.getSlug(),
                        s.getSortOrder(),
                        categoriesBySegment.getOrDefault(s.getId(), List.of())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<ProductResource> searchPublicProducts(
            String query,
            UUID categoryId,
            UUID segmentId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            String sort,
            String cursor,
            int limit
    ) {
        ProductSlice slice = productRepository.searchPublicProducts(
                query, categoryId, segmentId, minPrice, maxPrice, inStock, sort, cursor, limit
        );
        return new CursorPageResponse<>(toProductResourceList(slice.items()), slice.nextCursor(), slice.hasNext());
    }

    @Cacheable(value = "catalog:product", key = "#id")
    @Transactional(readOnly = true)
    public ProductResource getPublicProduct(UUID id) {
        ProductEntity product = productRepository.findById(id)
                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        List<ProductMediaEntity> media = resolveMediaUrls(
                mediaRepository.findByProductIdOrderByMainDescSortOrderAsc(product.getId())
        );
        return ProductResource.from(product, parseAttributes(product.getAttributesJson()), media);
    }

    @Transactional(readOnly = true)
    public List<ProductResource> listSellerProducts(String sellerSub) {
        List<ProductEntity> products = productRepository.findBySellerSubOrderByCreatedAtDesc(sellerSub);
        return toProductResourceList(products);
    }

    @CacheEvict(value = "catalog:product", key = "#result.id()")
    @Transactional
    public ProductResource createProduct(String sellerSub, CreateProductRequest request) {
        if (!categoryRepository.existsById(request.categoryId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category not found");
        }
        String slug = toSlug(request.title()) + "-" + UUID.randomUUID().toString().substring(0, 6);
        ProductEntity product = new ProductEntity(
                UUID.randomUUID(),
                sellerSub,
                request.categoryId(),
                request.title().trim(),
                slug,
                request.description(),
                request.price(),
                "UAH",
                request.stockQuantity(),
                serializeAttributes(request.attributes()),
                ProductStatus.ACTIVE
        );
        ProductEntity saved = productRepository.save(product);
        return ProductResource.from(saved, parseAttributes(saved.getAttributesJson()), List.of());
    }

    @CacheEvict(value = "catalog:product", key = "#productId")
    @Transactional
    public ProductResource updateProduct(UUID productId, String callerSub, boolean isAdmin, UpdateProductRequest request) {
        ProductEntity product = findOwnedProduct(productId, callerSub, isAdmin);
        if (request.categoryId() != null) {
            if (!categoryRepository.existsById(request.categoryId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Category not found");
            }
            product.setCategoryId(request.categoryId());
        }
        if (request.title() != null && !request.title().isBlank()) {
            product.setTitle(request.title().trim());
        }
        if (request.description() != null) {
            product.setDescription(request.description());
        }
        if (request.price() != null) {
            product.setPrice(request.price());
        }
        if (request.stockQuantity() != null) {
            product.setStockQuantity(request.stockQuantity());
        }
        if (request.attributes() != null) {
            product.setAttributesJson(serializeAttributes(request.attributes()));
        }
        if (request.status() != null) {
            product.setStatus(request.status());
        }
        ProductEntity saved = productRepository.save(product);
        List<ProductMediaEntity> media = mediaRepository.findByProductIdOrderByMainDescSortOrderAsc(saved.getId());
        return ProductResource.from(saved, parseAttributes(saved.getAttributesJson()), media);
    }

    @CacheEvict(value = "catalog:product", key = "#productId")
    @Transactional
    public void deleteProduct(UUID productId, String callerSub, boolean isAdmin) {
        ProductEntity product = findOwnedProduct(productId, callerSub, isAdmin);
        productRepository.delete(product);
    }

    @CacheEvict(value = "catalog:product", key = "#productId")
    @Transactional
    public ProductMediaResource attachMedia(UUID productId, String callerSub, boolean isAdmin, AttachMediaRequest request) {
        ProductEntity product = findOwnedProduct(productId, callerSub, isAdmin);
        if (request.isMain()) {
            List<ProductMediaEntity> existing = mediaRepository.findByProductIdOrderByMainDescSortOrderAsc(product.getId());
            existing.forEach(m -> m.setMain(false));
            mediaRepository.saveAll(existing);
        }
        ProductMediaEntity media = new ProductMediaEntity(
                UUID.randomUUID(),
                product.getId(),
                request.s3Key(),
                request.url(),
                request.mediaType(),
                request.isMain(),
                request.sortOrder()
        );
        return ProductMediaResource.from(mediaRepository.save(media));
    }

    @CacheEvict(value = "catalog:product", key = "#productId")
    @Transactional
    public void deleteMedia(UUID productId, UUID mediaId, String callerSub, boolean isAdmin) {
        findOwnedProduct(productId, callerSub, isAdmin);
        ProductMediaEntity media = mediaRepository.findById(mediaId)
                .filter(m -> m.getProductId().equals(productId))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Media not found"));
        mediaRepository.delete(media);
    }

    @CacheEvict(value = "catalog:segments", allEntries = true)
    @Transactional
    public SegmentResource createSegment(CreateSegmentRequest request) {
        SegmentEntity segment = segmentRepository.save(new SegmentEntity(
                UUID.randomUUID(), request.name().trim(), request.slug().trim(), request.sortOrder()
        ));
        return new SegmentResource(segment.getId(), segment.getName(), segment.getSlug(), segment.getSortOrder(), List.of());
    }

    @CacheEvict(value = "catalog:segments", allEntries = true)
    @Transactional
    public CategoryResource createCategory(CreateCategoryRequest request) {
        if (!segmentRepository.existsById(request.segmentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Segment not found");
        }
        CategoryEntity category = categoryRepository.save(new CategoryEntity(
                UUID.randomUUID(), request.segmentId(), request.name().trim(), request.slug().trim(), request.sortOrder()
        ));
        return new CategoryResource(category.getId(), category.getSegmentId(), category.getName(), category.getSlug(), category.getSortOrder());
    }

    private ProductEntity findOwnedProduct(UUID productId, String callerSub, boolean isAdmin) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!isAdmin && !product.getSellerSub().equals(callerSub)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this product");
        }
        return product;
    }

    private List<ProductResource> toProductResourceList(List<ProductEntity> products) {
        List<UUID> ids = products.stream().map(ProductEntity::getId).toList();
        Map<UUID, List<ProductMediaEntity>> mediaByProduct = ids.isEmpty()
                ? Map.of()
                : mediaRepository.findByProductIdInOrderByMainDescSortOrderAsc(ids)
                        .stream()
                        .collect(Collectors.groupingBy(ProductMediaEntity::getProductId));
        return products.stream()
                .map(p -> ProductResource.from(
                        p,
                        parseAttributes(p.getAttributesJson()),
                        resolveMediaUrls(mediaByProduct.getOrDefault(p.getId(), List.of()))
                ))
                .toList();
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

    private Map<String, String> parseAttributes(String json) {
        if (json == null || json.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private String serializeAttributes(Map<String, String> attributes) {
        if (attributes == null || attributes.isEmpty()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(attributes);
        } catch (Exception e) {
            return "{}";
        }
    }

    private String toSlug(String input) {
        String clean = input.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return clean.isBlank() ? "product" : clean;
    }
}
