package dev.springbox.catalog.admin;

import dev.springbox.catalog.dto.CatalogDtos.AdminCategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.CategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.SegmentResource;
import dev.springbox.catalog.dto.CatalogRequests.CreateCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateSegmentRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateCategoryRequest;
import dev.springbox.catalog.product.CatalogService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogController {

    private final CatalogService catalogService;

    public AdminCatalogController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping("/categories")
    public List<AdminCategoryResource> listCategories() {
        return catalogService.listAdminCategories();
    }

    @PostMapping("/segments")
    @ResponseStatus(HttpStatus.CREATED)
    public SegmentResource createSegment(@Valid @RequestBody CreateSegmentRequest request) {
        return catalogService.createSegment(request);
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResource createCategory(@Valid @RequestBody CreateCategoryRequest request) {
        return catalogService.createCategory(request);
    }

    @PatchMapping("/categories/{id}")
    public AdminCategoryResource updateCategory(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateCategoryRequest request
    ) {
        return catalogService.updateCategory(id, request);
    }

    @DeleteMapping("/categories/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCategory(@PathVariable UUID id) {
        catalogService.deleteCategory(id);
    }
}
