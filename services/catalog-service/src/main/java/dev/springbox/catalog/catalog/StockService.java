package dev.springbox.catalog.catalog;

import dev.springbox.catalog.config.ApiException;
import dev.springbox.catalog.dto.StockDtos.StockAdjustmentItem;
import dev.springbox.catalog.product.ProductRepository;
import dev.springbox.catalog.product.ProductStatus;
import java.util.List;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockService {

    private final ProductRepository productRepository;

    public StockService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", allEntries = true),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
    @Transactional
    public void reserveStock(List<StockAdjustmentItem> items) {
        for (StockAdjustmentItem item : items) {
            int updated = productRepository.decrementStockIfAvailable(
                    item.productId(),
                    item.quantity(),
                    ProductStatus.ACTIVE
            );
            if (updated == 0) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        "INSUFFICIENT_STOCK",
                        "Insufficient stock or inactive product: " + item.productId()
                );
            }
        }
    }

    @Caching(evict = {
            @CacheEvict(value = "catalog:product", allEntries = true),
            @CacheEvict(value = "catalog:segments", allEntries = true)
    })
    @Transactional
    public void releaseStock(List<StockAdjustmentItem> items) {
        for (StockAdjustmentItem item : items) {
            productRepository.incrementStock(item.productId(), item.quantity());
        }
    }
}
