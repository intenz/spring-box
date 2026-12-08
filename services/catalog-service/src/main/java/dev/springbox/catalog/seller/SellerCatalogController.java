package dev.springbox.catalog.seller;

import dev.springbox.catalog.dto.CatalogDtos.AdminCategoryResource;
import dev.springbox.catalog.dto.CatalogDtos.ProductMediaResource;
import dev.springbox.catalog.dto.CatalogDtos.ProductResource;
import dev.springbox.catalog.dto.CatalogRequests.AttachMediaRequest;
import dev.springbox.catalog.dto.CatalogRequests.CreateProductRequest;
import dev.springbox.catalog.dto.CatalogRequests.PresignMediaRequest;
import dev.springbox.catalog.dto.CatalogRequests.SuggestCategoryRequest;
import dev.springbox.catalog.dto.CatalogRequests.UpdateProductRequest;
import dev.springbox.catalog.media.MediaStorageService;
import dev.springbox.catalog.media.MediaStorageService.PresignResult;
import dev.springbox.catalog.product.SellerProductService;
import dev.springbox.catalog.segment.CategoryManagementService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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
@RequestMapping("/api/v1/seller")
@PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
public class SellerCatalogController {

    private final SellerProductService sellerProductService;
    private final CategoryManagementService categoryManagementService;
    private final MediaStorageService mediaStorageService;

    public SellerCatalogController(
            SellerProductService sellerProductService,
            CategoryManagementService categoryManagementService,
            MediaStorageService mediaStorageService
    ) {
        this.sellerProductService = sellerProductService;
        this.categoryManagementService = categoryManagementService;
        this.mediaStorageService = mediaStorageService;
    }

    @GetMapping("/products")
    public List<ProductResource> listMyProducts(@AuthenticationPrincipal Jwt jwt) {
        return sellerProductService.listSellerProducts(jwt.getSubject());
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductResource createProduct(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateProductRequest request
    ) {
        return sellerProductService.createProduct(jwt.getSubject(), request);
    }

    @PatchMapping("/products/{id}")
    public ProductResource updateProduct(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @Valid @RequestBody UpdateProductRequest request
    ) {
        return sellerProductService.updateProduct(id, jwt.getSubject(), isAdmin(auth), request);
    }

    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth
    ) {
        sellerProductService.deleteProduct(id, jwt.getSubject(), isAdmin(auth));
    }

    @PostMapping("/media/presign")
    public PresignResult presignUpload(@Valid @RequestBody PresignMediaRequest request) {
        return mediaStorageService.generateUploadUrl(request.fileName(), request.contentType(), request.mediaType());
    }

    @PostMapping("/products/{id}/media")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductMediaResource attachMedia(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth,
            @Valid @RequestBody AttachMediaRequest request
    ) {
        return sellerProductService.attachMedia(id, jwt.getSubject(), isAdmin(auth), request);
    }

    @DeleteMapping("/products/{productId}/media/{mediaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMedia(
            @PathVariable UUID productId,
            @PathVariable UUID mediaId,
            @AuthenticationPrincipal Jwt jwt,
            Authentication auth
    ) {
        sellerProductService.deleteMedia(productId, mediaId, jwt.getSubject(), isAdmin(auth));
    }

    @PostMapping("/categories/suggest")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCategoryResource suggestCategory(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SuggestCategoryRequest request
    ) {
        return categoryManagementService.suggestCategory(jwt.getSubject(), request);
    }

    private boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }
}
