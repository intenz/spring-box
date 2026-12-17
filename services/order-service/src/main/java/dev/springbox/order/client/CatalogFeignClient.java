package dev.springbox.order.client;

import dev.springbox.order.client.CatalogClient.CatalogProduct;
import dev.springbox.order.client.CatalogClient.StockAdjustRequest;
import java.util.UUID;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "catalog-service")
public interface CatalogFeignClient {

    @GetMapping("/api/v1/catalog/products/{id}")
    CatalogProduct getProduct(@PathVariable("id") UUID id);

    @PostMapping("/api/v1/internal/stock/reserve")
    void reserveStock(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody StockAdjustRequest request
    );

    @PostMapping("/api/v1/internal/stock/release")
    void releaseStock(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestBody StockAdjustRequest request
    );
}
