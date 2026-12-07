package dev.springbox.order.client;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CatalogClient {

    private final RestClient restClient;

    public CatalogClient(@Value("${CATALOG_SERVICE_URL:http://localhost:8082}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public CatalogProduct getProduct(UUID productId) {
        try {
            CatalogProduct product = restClient.get()
                    .uri("/api/v1/catalog/products/{id}", productId)
                    .retrieve()
                    .body(CatalogProduct.class);
            if (product == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found: " + productId);
            }
            return product;
        } catch (HttpClientErrorException.NotFound ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Product not found: " + productId);
        }
    }

    public void reserveStock(String bearerToken, List<StockItem> items) {
        try {
            var requestSpec = restClient.post()
                    .uri("/api/v1/internal/stock/reserve")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new StockAdjustRequest(items));
            if (bearerToken != null && !bearerToken.isBlank()) {
                requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
            }
            requestSpec.retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Conflict ex) {
            String detail = ex.getResponseBodyAsString();
            String msg = (detail != null && !detail.isBlank()) ? detail : "Insufficient stock";
            throw new ResponseStatusException(HttpStatus.CONFLICT, msg);
        }
    }

    public void releaseStock(String bearerToken, List<StockItem> items) {
        var requestSpec = restClient.post()
                .uri("/api/v1/internal/stock/release")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new StockAdjustRequest(items));
        if (bearerToken != null && !bearerToken.isBlank()) {
            requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
        }
        requestSpec.retrieve().toBodilessEntity();
    }

    public record CatalogMedia(
            UUID id,
            String s3Key,
            String url,
            String mediaType,
            boolean isMain,
            int sortOrder
    ) {
    }

    public record CatalogProduct(
            UUID id,
            String sellerSub,
            UUID categoryId,
            String title,
            String slug,
            String description,
            BigDecimal price,
            String currency,
            int stockQuantity,
            String status,
            List<CatalogMedia> media
    ) {
        public String mainImageUrl() {
            if (media == null || media.isEmpty()) {
                return null;
            }
            return media.stream()
                    .filter(CatalogMedia::isMain)
                    .map(CatalogMedia::url)
                    .findFirst()
                    .orElse(media.getFirst().url());
        }
    }

    public record StockItem(UUID productId, int quantity) {
    }

    public record StockAdjustRequest(List<StockItem> items) {
    }
}
