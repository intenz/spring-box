package dev.springbox.catalog.catalog;

import dev.springbox.catalog.dto.CatalogRequests.StockAdjustmentRequest;
import dev.springbox.catalog.product.CatalogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/internal/stock")
public class InternalStockController {

    private final CatalogService catalogService;

    public InternalStockController(CatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @PostMapping("/reserve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reserveStock(@Valid @RequestBody StockAdjustmentRequest request) {
        catalogService.reserveStock(request.items());
    }

    @PostMapping("/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void releaseStock(@Valid @RequestBody StockAdjustmentRequest request) {
        catalogService.releaseStock(request.items());
    }
}
