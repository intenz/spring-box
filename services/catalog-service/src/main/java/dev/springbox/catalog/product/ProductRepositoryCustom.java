package dev.springbox.catalog.product;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface ProductRepositoryCustom {

    record ProductSlice(List<ProductEntity> items, String nextCursor, boolean hasNext) {
    }

    ProductSlice searchPublicProducts(
            String query,
            UUID categoryId,
            UUID segmentId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            String sort,
            String cursor,
            int limit
    );
}
