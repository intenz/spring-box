package dev.springbox.order.cart;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cart.storage", havingValue = "memory")
public class InMemoryCartStore implements CartStore {

    private final ConcurrentHashMap<String, ConcurrentHashMap<UUID, Integer>> store = new ConcurrentHashMap<>();

    @Override
    public Map<UUID, Integer> getCart(String buyerSub) {
        Map<UUID, Integer> items = store.get(buyerSub);
        return items == null ? Map.of() : new LinkedHashMap<>(items);
    }

    @Override
    public void putItem(String buyerSub, UUID productId, int quantity) {
        store.computeIfAbsent(buyerSub, ignored -> new ConcurrentHashMap<>())
                .put(productId, quantity);
    }

    @Override
    public void removeItem(String buyerSub, UUID productId) {
        Map<UUID, Integer> items = store.get(buyerSub);
        if (items != null) {
            items.remove(productId);
        }
    }

    @Override
    public void clearCart(String buyerSub) {
        store.remove(buyerSub);
    }
}
