package dev.springbox.catalog.product;

import dev.springbox.catalog.dto.ProductDtos.ProductSearchFilter;
import java.util.List;

public interface ProductRepositoryCustom {

    record ProductSlice(List<ProductEntity> items, String nextCursor, boolean hasNext) {
    }

    ProductSlice searchPublicProducts(ProductSearchFilter filter);
}
