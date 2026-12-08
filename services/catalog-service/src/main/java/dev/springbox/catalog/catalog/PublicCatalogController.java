package dev.springbox.catalog.catalog;

import dev.springbox.catalog.dto.CatalogDtos.CursorPageResponse;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/catalog")
public class PublicCatalogController {

    private final PublicCatalogService publicCatalogService;

    public PublicCatalogController(PublicCatalogService publicCatalogService) {
        this.publicCatalogService = publicCatalogService;
    }

    @GetMapping("/segments")
    public List<SegmentResource> listSegments(@RequestParam(defaultValue = "false") boolean includeEmpty) {
        return publicCatalogService.listSegmentsWithCategories(includeEmpty);
    }

    @GetMapping("/products")
    public CursorPageResponse<ProductResource> listProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID segmentId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "20") int limit
    ) {
        return publicCatalogService.searchPublicProducts(
                q, categoryId, segmentId, minPrice, maxPrice, inStock, sort, cursor, limit
        );
    }

    @GetMapping("/products/{id}")
    public ProductResource getProduct(@PathVariable UUID id) {
        return publicCatalogService.getPublicProduct(id);
    }
}
