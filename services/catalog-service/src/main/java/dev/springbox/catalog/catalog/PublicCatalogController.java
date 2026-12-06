package dev.springbox.catalog.catalog;

import dev.springbox.catalog.dto.CatalogDtos.CursorPageResponse;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.product.CatalogService;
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

    private final CatalogService catalogService;

    public PublicCatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/segments")
    public List<SegmentResource> listSegments(@RequestParam(defaultValue = "false") boolean includeEmpty) {
        return catalogService.listSegmentsWithCategories(includeEmpty);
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
        return catalogService.searchPublicProducts(
                q, categoryId, segmentId, minPrice, maxPrice, inStock, sort, cursor, limit
        );
    }

    @GetMapping("/products/{id}")
    public ProductResource getProduct(@PathVariable UUID id) {
        return catalogService.getPublicProduct(id);
    }
}
