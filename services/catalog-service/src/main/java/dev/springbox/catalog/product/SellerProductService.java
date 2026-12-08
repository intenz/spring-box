package dev.springbox.catalog.product;

import dev.springbox.catalog.dto.CatalogDtos.ProductMediaResource;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogRequests.AttachMediaRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateProductRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateProductRequest;
import dev.springbox.catalog.segment.CategoryRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SellerProductService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final ProductMediaRepository mediaRepository;
    private final ProductMapper productMapper;

    public SellerProductService(
            CategoryRepository categoryRepository,
            ProductRepository productRepository,
            ProductMediaRepository mediaRepository,
            ProductMapper productMapper
    ) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.mediaRepository = mediaRepository;
        this.productMapper = productMapper;
    }

    @Transactional(readOnly = true)
    public List<ProductResource> listSellerProducts(String sellerSub) {
        List<ProductEntity> products = productRepository.findBySellerSubOrderByCreatedAtDesc(sellerSub);
        return productMapper.toProductResourceList(products);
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
        String slug = SlugUtils.toSlug(request.title()) + "-" + UUID.randomUUID().toString().substring(0, 6);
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
                productMapper.serializeAttributes(request.attributes()),
                ProductStatus.ACTIVE
        );
        ProductEntity saved = productRepository.save(product);
        return productMapper.toProductResource(saved, List.of());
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
            product.setAttributesJson(productMapper.serializeAttributes(request.attributes()));
        }
        if (request.status() != null) {
            product.setStatus(request.status());
        }
        ProductEntity saved = productRepository.save(product);
        List<ProductMediaEntity> media = mediaRepository.findByProductIdOrderByMainDescSortOrderAsc(saved.getId());
        return productMapper.toProductResource(saved, media);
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

    private ProductEntity findOwnedProduct(UUID productId, String callerSub, boolean isAdmin) {
        ProductEntity product = productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found"));
        if (!isAdmin && !product.getSellerSub().equals(callerSub)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not own this product");
        }
        return product;
    }
}
