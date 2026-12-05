package dev.springbox.catalog.catalog;

import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.product.CatalogService;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog")
public class PublicCatalogController {

    private final CatalogService catalogService;

    public PublicCatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/segments")
    public List<SegmentResource> listSegments() {
        return catalogService.listSegmentsWithCategories();
    }

    @GetMapping("/products")
    public Page<ProductResource> listProducts(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID segmentId,
            @RequestParam(required = false) String q,
            Pageable pageable
    ) {
        return catalogService.searchPublicProducts(categoryId, segmentId, q, pageable);
    }

    @GetMapping("/products/{id}")
    public ProductResource getProduct(@PathVariable UUID id) {
        return catalogService.getPublicProduct(id);
    }
}
