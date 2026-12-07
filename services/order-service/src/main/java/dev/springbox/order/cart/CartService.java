package dev.springbox.order.cart;

import dev.springbox.order.client.CatalogClient;
import dev.springbox.order.client.CatalogClient.CatalogProduct;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CartService {

    private final CartStore cartStore;
    private final CatalogClient catalogClient;

    public CartService(CartStore cartStore, CatalogClient catalogClient) {
        this.cartStore = cartStore;
        this.catalogClient = catalogClient;
    }

    public CartResponse getCart(String buyerSub) {
        Map<UUID, Integer> rawItems = cartStore.getCart(buyerSub);
        List<CartItemResponse> items = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalItems = 0;
        String currency = "UAH";

        for (Map.Entry<UUID, Integer> entry : rawItems.entrySet()) {
            UUID productId = entry.getKey();
            int quantity = entry.getValue();
            CatalogProduct product;
            try {
                product = catalogClient.getProduct(productId);
            } catch (ResponseStatusException ex) {
                continue;
            }
            if (product == null) {
                continue;
            }
            BigDecimal lineTotal = product.price().multiply(BigDecimal.valueOf(quantity));
            currency = product.currency() != null ? product.currency() : currency;
            totalAmount = totalAmount.add(lineTotal);
            totalItems += quantity;

            items.add(new CartItemResponse(
                    product.id(),
                    product.title(),
                    product.price(),
                    currency,
                    quantity,
                    lineTotal,
                    product.stockQuantity(),
                    product.mainImageUrl(),
                    product.sellerSub()
            ));
        }

        return new CartResponse(items, totalAmount, totalItems, currency);
    }

    public CartResponse putItem(String buyerSub, UUID productId, int quantity) {
        catalogClient.getProduct(productId);
        cartStore.putItem(buyerSub, productId, quantity);
        return getCart(buyerSub);
    }

    public CartResponse removeItem(String buyerSub, UUID productId) {
        cartStore.removeItem(buyerSub, productId);
        return getCart(buyerSub);
    }

    public void clearCart(String buyerSub) {
        cartStore.clearCart(buyerSub);
    }

    public Map<UUID, Integer> getRawCart(String buyerSub) {
        return cartStore.getCart(buyerSub);
    }

    public record CartItemResponse(
            UUID productId,
            String title,
            BigDecimal price,
            String currency,
            int quantity,
            BigDecimal lineTotal,
            int stockQuantity,
            String imageUrl,
            String sellerSub
    ) {
    }

    public record CartResponse(
            List<CartItemResponse> items,
            BigDecimal totalAmount,
            int totalItems,
            String currency
    ) {
    }
}
