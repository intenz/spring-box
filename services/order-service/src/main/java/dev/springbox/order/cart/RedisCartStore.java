package dev.springbox.order.cart;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.cart.storage", havingValue = "redis", matchIfMissing = true)
public class RedisCartStore implements CartStore {

    private static final String KEY_PREFIX = "cart:";
    private static final Duration CART_TTL = Duration.ofDays(7);

    private final RedisTemplate<String, String> redisTemplate;

    public RedisCartStore(RedisTemplate<String, String> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Map<UUID, Integer> getCart(String buyerSub) {
        Map<Object, Object> entries = redisTemplate.opsForHash().entries(key(buyerSub));
        Map<UUID, Integer> result = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> entry : entries.entrySet()) {
            UUID productId = UUID.fromString(entry.getKey().toString());
            int qty = Integer.parseInt(entry.getValue().toString());
            result.put(productId, qty);
        }
        return result;
    }

    @Override
    public void putItem(String buyerSub, UUID productId, int quantity) {
        String key = key(buyerSub);
        redisTemplate.opsForHash().put(key, productId.toString(), String.valueOf(quantity));
        redisTemplate.expire(key, CART_TTL);
    }

    @Override
    public void removeItem(String buyerSub, UUID productId) {
        redisTemplate.opsForHash().delete(key(buyerSub), productId.toString());
    }

    @Override
    public void clearCart(String buyerSub) {
        redisTemplate.delete(key(buyerSub));
    }

    private String key(String buyerSub) {
        return KEY_PREFIX + buyerSub;
    }
}
