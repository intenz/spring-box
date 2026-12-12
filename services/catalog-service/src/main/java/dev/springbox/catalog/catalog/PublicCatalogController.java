package dev.springbox.catalog.catalog;

import dev.springbox.catalog.dto.ProductDtos.CursorPageResponse;
import dev.springbox.catalog.dto.ProductDtos.ProductResource;
import dev.springbox.catalog.dto.ProductDtos.ProductSearchFilter;
import dev.springbox.catalog.dto.CategoryDtos.SegmentResource;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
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
    public CursorPageResponse<ProductResource> listProducts(@ModelAttribute ProductSearchFilter filter) {
        return publicCatalogService.searchPublicProducts(filter);
    }

    @GetMapping("/products/{id}")
    public ProductResource getProduct(@PathVariable UUID id) {
        return publicCatalogService.getPublicProduct(id);
    }
}
