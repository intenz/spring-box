package dev.springbox.order.dto;

import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public final class CartDtos {

    private CartDtos() {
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

    public record UpdateCartItemRequest(@Min(1) int quantity) {
    }
}
