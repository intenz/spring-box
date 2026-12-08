package dev.springbox.catalog.segment;

import dev.springbox.catalog.dto.CatalogDtos.AdminCategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.CategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.dto.CatalogRequests.CreateCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateSegmentRequest;
import dev.springbox.catalog.dto.CatalogRequests.SuggestCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateCategoryRequest;
import dev.springbox.catalog.product.ProductRepository;
import dev.springbox.catalog.product.SlugUtils;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CategoryManagementService {

    private final SegmentRepository segmentRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryManagementService(
            SegmentRepository segmentRepository,
            CategoryRepository categoryRepository,
            ProductRepository productRepository
    ) {
        this.segmentRepository = segmentRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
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

        String baseSlug = SlugUtils.transliterateToSlug(name);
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
}
