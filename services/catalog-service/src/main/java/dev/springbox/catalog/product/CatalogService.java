package dev.springbox.catalog.product;

import dev.springbox.catalog.dto.CatalogDtos.AdminCategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.CategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.CursorPageResponse;
import dev.springbox.catalog.dto.CatalogDtos.ProductMediaResource;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.dto.CatalogRequests.AttachMediaRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateProductRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateSegmentRequest;
import dev.springbox.catalog.dto.CatalogRequests.StockAdjustmentItem;
import dev.springbox.catalog.dto.CatalogRequests.SuggestCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateProductRequest;
import dev.springbox.catalog.media.MediaStorageService;
import dev.springbox.catalog.segment.CategoryEntity;
import dev.springbox.catalog.segment.CategoryRepository;
import dev.springbox.catalog.segment.CategoryStatus;
import dev.springbox.catalog.segment.SegmentEntity;
import dev.springbox.catalog.segment.SegmentRepository;
import dev.springbox.catalog.product.ProductRepositoryCustom.ProductSlice;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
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

    @Cacheable(value = "catalog:segments", key = "#includeEmpty")
    @Transactional(readOnly = true)
    public List<SegmentResource> listSegmentsWithCategories(boolean includeEmpty) {
        List<SegmentEntity> segments = segmentRepository.findAllByOrderBySortOrderAscNameAsc();
        List<CategoryEntity> activeCategories = includeEmpty
                ? categoryRepository.findByStatusOrderBySortOrderAscNameAsc(CategoryStatus.ACTIVE)
                : categoryRepository.findActiveWithProducts(CategoryStatus.ACTIVE, ProductStatus.ACTIVE);
        Map<UUID, List<CategoryResource>> categoriesBySegment = activeCategories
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
                .filter(s -> includeEmpty || !s.categories().isEmpty())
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

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", key = "#result.id()"),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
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

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", key = "#productId"),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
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

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", key = "#productId"),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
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

    @Transactional(readOnly = true)
    public List<AdminCategoryResource> listAdminCategories() {
        Map<UUID, SegmentEntity> segmentsById = segmentRepository.findAllByOrderBySortOrderAscNameAsc()
                .stream()
                .collect(Collectors.toMap(SegmentEntity::getId, s -> s));

        return categoryRepository.findAllByOrderBySortOrderAscNameAsc()
                .stream()
                .sorted(Comparator
                        .comparingInt((CategoryEntity c) -> {
                            SegmentEntity seg = segmentsById.get(c.getSegmentId());
                            return seg != null ? seg.getSortOrder() : Integer.MAX_VALUE;
                        })
                        .thenComparingInt(CategoryEntity::getSortOrder)
                        .thenComparing(CategoryEntity::getName))
                .map(c -> {
                    SegmentEntity seg = segmentsById.get(c.getSegmentId());
                    String segmentName = seg != null ? seg.getName() : "";
                    return AdminCategoryResource.from(c, segmentName);
                })
                .toList();
    }

    @CacheEvict(value = "catalog:segments", allEntries = true)
    @Transactional
    public SegmentResource createSegment(CreateSegmentRequest request) {
        String name = request.name().trim();
        String slug = request.slug().trim().toLowerCase();
        if (segmentRepository.existsBySlug(slug) || segmentRepository.existsByNameIgnoreCase(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Segment with this name or slug already exists");
        }
        SegmentEntity segment = segmentRepository.save(new SegmentEntity(
                UUID.randomUUID(), name, slug, request.sortOrder()
        ));
        return new SegmentResource(segment.getId(), segment.getName(), segment.getSlug(), segment.getSortOrder(), List.of());
    }

    @CacheEvict(value = "catalog:segments", allEntries = true)
    @Transactional
    public CategoryResource createCategory(CreateCategoryRequest request) {
        if (!segmentRepository.existsById(request.segmentId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Segment not found");
        }
        String name = request.name().trim();
        String slug = request.slug().trim().toLowerCase();
        if (categoryRepository.existsBySlug(slug) || categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category with this name or slug already exists");
        }
        CategoryEntity category = categoryRepository.save(new CategoryEntity(
                UUID.randomUUID(), request.segmentId(), name, slug, request.sortOrder(), CategoryStatus.ACTIVE, null
        ));
        return new CategoryResource(category.getId(), category.getSegmentId(), category.getName(), category.getSlug(), category.getSortOrder());
    }

    @CacheEvict(value = "catalog:segments", allEntries = true)
    @Transactional
    public AdminCategoryResource updateCategory(UUID id, UpdateCategoryRequest request) {
        CategoryEntity category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));

        if (request.segmentId() != null) {
            if (!segmentRepository.existsById(request.segmentId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Segment not found");
            }
            category.setSegmentId(request.segmentId());
        }
        if (request.name() != null && !request.name().isBlank()) {
            String name = request.name().trim();
            if (categoryRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Category with this name already exists");
            }
            category.setName(name);
        }
        if (request.slug() != null && !request.slug().isBlank()) {
            String slug = request.slug().trim().toLowerCase();
            if (categoryRepository.existsBySlugAndIdNot(slug, id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Category with this slug already exists");
            }
            category.setSlug(slug);
        }
        if (request.sortOrder() != null) {
            category.setSortOrder(request.sortOrder());
        }
        if (request.status() != null) {
            category.setStatus(request.status());
        }

        CategoryEntity saved = categoryRepository.save(category);
        String segmentName = segmentRepository.findById(saved.getSegmentId())
                .map(SegmentEntity::getName)
                .orElse("");
        return AdminCategoryResource.from(saved, segmentName);
    }

    @CacheEvict(value = "catalog:segments", allEntries = true)
    @Transactional
    public void deleteCategory(UUID id) {
        CategoryEntity category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Category not found"));
        if (productRepository.existsByCategoryId(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category has products and cannot be deleted");
        }
        categoryRepository.delete(category);
    }

    @Transactional
    public AdminCategoryResource suggestCategory(String sellerSub, SuggestCategoryRequest request) {
        SegmentEntity segment = segmentRepository.findById(request.segmentId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Segment not found"));

        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category with this name already exists");
        }

        String baseSlug = transliterateToSlug(name);
        String slug = baseSlug.isBlank()
                ? "category-" + UUID.randomUUID().toString().substring(0, 8)
                : baseSlug;

        if (categoryRepository.existsBySlug(slug)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Category with this slug already exists");
        }

        CategoryEntity saved = categoryRepository.save(new CategoryEntity(
                UUID.randomUUID(),
                segment.getId(),
                name,
                slug,
                0,
                CategoryStatus.PENDING,
                sellerSub
        ));
        return AdminCategoryResource.from(saved, segment.getName());
    }

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", allEntries = true),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
    @Transactional
    public void reserveStock(List<StockAdjustmentItem> items) {
        for (StockAdjustmentItem item : items) {
            int updated = productRepository.decrementStockIfAvailable(
                    item.productId(),
                    item.quantity(),
                    ProductStatus.ACTIVE
            );
            if (updated == 0) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient stock or inactive product: " + item.productId()
                );
            }
        }
    }

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", allEntries = true),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
    @Transactional
    public void releaseStock(List<StockAdjustmentItem> items) {
        for (StockAdjustmentItem item : items) {
            productRepository.incrementStock(item.productId(), item.quantity());
        }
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

    private String transliterateToSlug(String input) {
        StringBuilder sb = new StringBuilder();
        String lower = input.toLowerCase();
        for (int i = 0; i < lower.length(); i++) {
            char ch = lower.charAt(i);
            sb.append(switch (ch) {
                case 'а' -> "a";
                case 'б' -> "b";
                case 'в' -> "v";
                case 'г' -> "h";
                case 'ґ' -> "g";
                case 'д' -> "d";
                case 'е' -> "e";
                case 'є' -> "ye";
                case 'ж' -> "zh";
                case 'з' -> "z";
                case 'и' -> "y";
                case 'і' -> "i";
                case 'ї' -> "yi";
                case 'й' -> "y";
                case 'к' -> "k";
                case 'л' -> "l";
                case 'м' -> "m";
                case 'н' -> "n";
                case 'о' -> "o";
                case 'п' -> "p";
                case 'р' -> "r";
                case 'с' -> "s";
                case 'т' -> "t";
                case 'у' -> "u";
                case 'ф' -> "f";
                case 'х' -> "kh";
                case 'ц' -> "ts";
                case 'ч' -> "ch";
                case 'ш' -> "sh";
                case 'щ' -> "shch";
                case 'ь', '\'', '’' -> "";
                case 'ю' -> "yu";
                case 'я' -> "ya";
                case 'ы' -> "y";
                case 'э' -> "e";
                case 'ё' -> "yo";
                case 'ъ' -> "";
                default -> String.valueOf(ch);
            });
        }
        return sb.toString()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");
    }
}
