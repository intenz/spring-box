package dev.springbox.order.dto;

import dev.springbox.order.order.OrderEntity;
import dev.springbox.order.order.OrderItemEntity;
import dev.springbox.order.order.OrderStatus;
import dev.springbox.order.order.PaymentMethod;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record CreateOrderRequest(
            @NotBlank String shippingAddress,
            @NotBlank String recipientName,
            @NotBlank String recipientPhone,
            @NotNull PaymentMethod paymentMethod
    ) {
    }

    public record CreateOrderResult(OrderResponse order, boolean created) {
    }

    public record OrderItemResponse(
            UUID id,
            UUID productId,
            String sellerSub,
            String titleSnapshot,
            BigDecimal priceSnapshot,
            int quantity,
            BigDecimal lineTotal
    ) {
        public static OrderItemResponse from(OrderItemEntity entity) {
            return new OrderItemResponse(
                    entity.getId(),
                    entity.getProductId(),
                    entity.getSellerSub(),
                    entity.getTitleSnapshot(),
                    entity.getPriceSnapshot(),
                    entity.getQuantity(),
                    entity.getLineTotal()
            );
        }
    }

    public record OrderResponse(
            UUID id,
            String buyerSub,
            OrderStatus status,
            BigDecimal totalAmount,
            String currency,
            String shippingAddress,
            String recipientName,
            String recipientPhone,
            PaymentMethod paymentMethod,
            String idempotencyKey,
            List<OrderItemResponse> items,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static OrderResponse from(OrderEntity entity) {
            return new OrderResponse(
                    entity.getId(),
                    entity.getBuyerSub(),
                    entity.getStatus(),
                    entity.getTotalAmount(),
                    entity.getCurrency(),
                    entity.getShippingAddress(),
                    entity.getRecipientName(),
                    entity.getRecipientPhone(),
                    entity.getPaymentMethod(),
                    entity.getIdempotencyKey(),
                    entity.getItems().stream().map(OrderItemResponse::from).toList(),
                    entity.getCreatedAt(),
                    entity.getUpdatedAt()
            );
        }
    }

    public record PaymentResultRequest(boolean succeeded) {
    }

    public record UpdateOrderStatusRequest(@NotNull OrderStatus status) {
    }
}
