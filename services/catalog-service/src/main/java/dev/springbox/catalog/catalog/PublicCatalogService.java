package dev.springbox.catalog.catalog;

import dev.springbox.catalog.dto.CatalogDtos.CategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.CursorPageResponse;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.product.ProductEntity;
import dev.springbox.catalog.product.ProductMapper;
import dev.springbox.catalog.product.ProductMediaEntity;
import dev.springbox.catalog.product.ProductMediaRepository;
import dev.springbox.catalog.product.ProductRepository;
import dev.springbox.catalog.product.ProductRepositoryCustom.ProductSlice;
import dev.springbox.catalog.product.ProductStatus;
import dev.springbox.catalog.segment.CategoryEntity;
import dev.springbox.catalog.segment.CategoryRepository;
import dev.springbox.catalog.segment.CategoryStatus;
import dev.springbox.catalog.segment.SegmentEntity;
import dev.springbox.catalog.segment.SegmentRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PublicCatalogService {

    private final SegmentRepository segmentRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductMediaRepository mediaRepository;
    private final ProductMapper productMapper;

    public PublicCatalogService(
            SegmentRepository segmentRepository,
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            ProductMediaRepository mediaRepository,
            ProductMapper productMapper
    ) {
        this.segmentRepository = segmentRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.mediaRepository = mediaRepository;
        this.productMapper = productMapper;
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
        return new CursorPageResponse<>(productMapper.toProductResourceList(slice.items()), slice.nextCursor(), slice.hasNext());
    }

    @Cacheable(value = "catalog:product", key = "#id")
    @Transactional(readOnly = true)
    public ProductResource getPublicProduct(UUID id) {
        ProductEntity product = productRepository.findById(id)
                .filter(p -> p.getStatus() == ProductStatus.ACTIVE)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        List<ProductMediaEntity> media = mediaRepository.findByProductIdOrderByMainDescSortOrderAsc(product.getId());
        return productMapper.toProductResourceWithResolvedMedia(product, media);
    }
}
