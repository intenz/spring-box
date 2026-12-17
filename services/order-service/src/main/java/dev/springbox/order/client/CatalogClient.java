package dev.springbox.order.client;

import dev.springbox.order.config.ApiException;
import feign.FeignException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class CatalogClient {

    private final CatalogFeignClient feignClient;

    public CatalogClient(CatalogFeignClient feignClient) {
        this.feignClient = feignClient;
    }

    public CatalogProduct getProduct(UUID productId) {
        try {
            CatalogProduct product = feignClient.getProduct(productId);
            if (product == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found: " + productId);
            }
            return product;
        } catch (FeignException.NotFound ex) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found: " + productId);
        }
    }

    public void reserveStock(String bearerToken, List<StockItem> items) {
        try {
            feignClient.reserveStock(formatBearer(bearerToken), new StockAdjustRequest(items));
        } catch (FeignException.Conflict ex) {
            String detail = ex.contentUTF8();
            String msg = (detail != null && !detail.isBlank()) ? detail : "Insufficient stock";
            throw new ApiException(HttpStatus.CONFLICT, "INSUFFICIENT_STOCK", msg);
        }
    }

    public void releaseStock(String bearerToken, List<StockItem> items) {
        feignClient.releaseStock(formatBearer(bearerToken), new StockAdjustRequest(items));
    }

    private String formatBearer(String bearerToken) {
        return (bearerToken != null && !bearerToken.isBlank()) ? "Bearer " + bearerToken : null;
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
