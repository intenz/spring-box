package dev.springbox.order.cart;

import java.util.Map;
import java.util.UUID;

public interface CartStore {

    Map<UUID, Integer> getCart(String buyerSub);

    void putItem(String buyerSub, UUID productId, int quantity);

    void removeItem(String buyerSub, UUID productId);

    void clearCart(String buyerSub);
}
