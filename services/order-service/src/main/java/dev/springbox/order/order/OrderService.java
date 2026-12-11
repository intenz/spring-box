package dev.springbox.order.order;

import dev.springbox.order.cart.CartService;
import dev.springbox.order.client.CatalogClient;
import dev.springbox.order.client.CatalogClient.CatalogProduct;
import dev.springbox.order.client.CatalogClient.StockItem;
import dev.springbox.order.outbox.OutboxEventEntity;
import dev.springbox.order.outbox.OutboxEventRepository;
import dev.springbox.order.saga.TemporalConfig.OrderSagaStarter;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderService {

    private static final Set<OrderStatus> SELLER_ALLOWED_STATUSES = Set.of(
            OrderStatus.PROCESSING,
            OrderStatus.SHIPPED,
            OrderStatus.DELIVERED
    );

    private static final Set<OrderStatus> NON_CANCELLABLE_STATUSES = Set.of(
            OrderStatus.SHIPPED,
            OrderStatus.DELIVERED,
            OrderStatus.CANCELLED
    );

    private final OrderRepository orderRepository;
    private final CartService cartService;
    private final CatalogClient catalogClient;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final OrderEventStreamService orderEventStreamService;
    private final OrderSagaStarter orderSagaStarter;

    public OrderService(
            OrderRepository orderRepository,
            CartService cartService,
            CatalogClient catalogClient,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            OrderEventStreamService orderEventStreamService,
            ObjectProvider<OrderSagaStarter> orderSagaStarterProvider
    ) {
        this.orderRepository = orderRepository;
        this.cartService = cartService;
        this.catalogClient = catalogClient;
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.orderEventStreamService = orderEventStreamService;
        this.orderSagaStarter = orderSagaStarterProvider.getIfAvailable();
    }

    @Transactional
    public CreateOrderResult createOrder(
            String buyerSub,
            String bearerToken,
            String idempotencyKey,
            CreateOrderRequest request
    ) {
        String normalizedKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        if (normalizedKey != null) {
            Optional<OrderEntity> existing = orderRepository.findByBuyerSubAndIdempotencyKey(buyerSub, normalizedKey);
            if (existing.isPresent()) {
                return new CreateOrderResult(OrderResponse.from(existing.get()), false);
            }
        }

        Map<UUID, Integer> rawCart = cartService.getRawCart(buyerSub);
        if (rawCart.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cart is empty");
        }

        List<StockItem> stockItems = new ArrayList<>();
        List<OrderItemEntity> orderItems = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        String currency = "UAH";

        for (Map.Entry<UUID, Integer> entry : rawCart.entrySet()) {
            UUID productId = entry.getKey();
            int quantity = entry.getValue();
            CatalogProduct product = catalogClient.getProduct(productId);
            if (product.currency() != null && !product.currency().isBlank()) {
                currency = product.currency();
            }
            BigDecimal lineTotal = product.price().multiply(BigDecimal.valueOf(quantity));
            totalAmount = totalAmount.add(lineTotal);
            stockItems.add(new StockItem(productId, quantity));
            orderItems.add(new OrderItemEntity(
                    null,
                    product.id(),
                    product.sellerSub(),
                    product.title(),
                    product.price(),
                    quantity,
                    lineTotal
            ));
        }

        catalogClient.reserveStock(bearerToken, stockItems);

        OrderStatus initialStatus = request.paymentMethod() == PaymentMethod.ONLINE_TEST
                ? OrderStatus.PENDING_PAYMENT
                : OrderStatus.NEW;

        OrderEntity order = new OrderEntity(
                null,
                buyerSub,
                initialStatus,
                totalAmount,
                currency,
                request.shippingAddress(),
                request.recipientName(),
                request.recipientPhone(),
                request.paymentMethod(),
                normalizedKey
        );
        orderItems.forEach(order::addItem);

        OrderEntity saved;
        try {
            saved = orderRepository.saveAndFlush(order);
        } catch (RuntimeException ex) {
            try {
                catalogClient.releaseStock(bearerToken, stockItems);
            } catch (RuntimeException ignored) {
                // Best-effort compensation if persistence fails after stock reservation
            }
            throw ex;
        }

        saveOutboxEvent(saved, "OrderCreated");
        cartService.clearCart(buyerSub);
        OrderResponse response = OrderResponse.from(saved);
        orderEventStreamService.publishOrderUpdate(response);
        if (initialStatus == OrderStatus.PENDING_PAYMENT && orderSagaStarter != null) {
            orderSagaStarter.startCheckoutSaga(saved.getId());
        }
        return new CreateOrderResult(response, true);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getMyOrders(String buyerSub) {
        return orderRepository.findByBuyerSubOrderByCreatedAtDesc(buyerSub).stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(UUID orderId, String requesterSub, boolean isAdmin) {
        OrderEntity order = findOrderOrThrow(orderId);
        boolean isBuyer = order.getBuyerSub().equals(requesterSub);
        boolean isSeller = order.getItems().stream()
                .anyMatch(item -> item.getSellerSub().equals(requesterSub));
        if (!isAdmin && !isBuyer && !isSeller) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied to order " + orderId);
        }
        return OrderResponse.from(order);
    }

    @Transactional
    public OrderResponse cancelOrder(UUID orderId, String requesterSub, boolean isAdmin, String bearerToken) {
        OrderEntity order = findOrderOrThrow(orderId);
        if (!isAdmin && !order.getBuyerSub().equals(requesterSub)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the order owner or admin can cancel");
        }
        if (NON_CANCELLABLE_STATUSES.contains(order.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Order cannot be cancelled in status " + order.getStatus()
            );
        }

        releaseOrderStock(order, bearerToken);

        order.setStatus(OrderStatus.CANCELLED);
        OrderEntity saved = orderRepository.save(order);
        saveOutboxEvent(saved, "OrderCancelled");
        OrderResponse response = OrderResponse.from(saved);
        orderEventStreamService.publishOrderUpdate(response);
        return response;
    }

    @Transactional
    public OrderResponse handlePaymentResult(
            UUID orderId,
            boolean succeeded,
            String callerSub,
            boolean isAdmin,
            String bearerToken
    ) {
        OrderEntity order = findOrderOrThrow(orderId);
        if (!isAdmin && !order.getBuyerSub().equals(callerSub)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only the order owner or admin can update payment result"
            );
        }
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            return OrderResponse.from(order);
        }

        if (succeeded) {
            order.setStatus(OrderStatus.PAID);
            OrderEntity saved = orderRepository.save(order);
            saveOutboxEvent(saved, "OrderPaid");
            OrderResponse response = OrderResponse.from(saved);
            orderEventStreamService.publishOrderUpdate(response);
            return response;
        }

        releaseOrderStock(order, bearerToken);
        order.setStatus(OrderStatus.CANCELLED);
        OrderEntity saved = orderRepository.save(order);
        saveOutboxEvent(saved, "OrderCancelled");
        OrderResponse response = OrderResponse.from(saved);
        orderEventStreamService.publishOrderUpdate(response);
        return response;
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> getSellerOrders(String sellerSub, boolean isAdmin) {
        List<OrderEntity> orders = isAdmin
                ? orderRepository.findAllByOrderByCreatedAtDesc()
                : orderRepository.findDistinctByItemsSellerSubOrderByCreatedAtDesc(sellerSub);
        return orders.stream()
                .map(OrderResponse::from)
                .toList();
    }

    @Transactional
    public OrderResponse updateSellerOrderStatus(
            UUID orderId,
            OrderStatus targetStatus,
            String sellerSub,
            boolean isAdmin
    ) {
        if (!SELLER_ALLOWED_STATUSES.contains(targetStatus)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Allowed seller statuses: PROCESSING, SHIPPED, DELIVERED"
            );
        }

        OrderEntity order = findOrderOrThrow(orderId);
        boolean ownsItem = order.getItems().stream()
                .anyMatch(item -> item.getSellerSub().equals(sellerSub));
        if (!isAdmin && !ownsItem) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller does not own items in this order");
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cancelled order cannot be updated");
        }

        order.setStatus(targetStatus);
        OrderEntity saved = orderRepository.save(order);
        OrderResponse response = OrderResponse.from(saved);
        orderEventStreamService.publishOrderUpdate(response);
        return response;
    }

    private void releaseOrderStock(OrderEntity order, String bearerToken) {
        List<StockItem> stockItems = order.getItems().stream()
                .map(item -> new StockItem(item.getProductId(), item.getQuantity()))
                .toList();
        if (!stockItems.isEmpty()) {
            catalogClient.releaseStock(bearerToken, stockItems);
        }
    }

    private OrderEntity findOrderOrThrow(UUID orderId) {
        return orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found: " + orderId));
    }

    private void saveOutboxEvent(OrderEntity order, String eventType) {
        List<OrderItemResponse> itemPayloads = order.getItems().stream()
                .map(OrderItemResponse::from)
                .toList();
        OrderOutboxPayload payload = new OrderOutboxPayload(
                order.getId(),
                order.getBuyerSub(),
                order.getTotalAmount(),
                order.getStatus().name(),
                itemPayloads
        );
        String payloadJson = objectMapper.writeValueAsString(payload);
        outboxEventRepository.save(new OutboxEventEntity("ORDER", order.getId(), eventType, payloadJson));
    }

    private record OrderOutboxPayload(
            UUID orderId,
            String buyerSub,
            BigDecimal totalAmount,
            String status,
            List<OrderItemResponse> items
    ) {
    }

    public record CreateOrderRequest(
            @jakarta.validation.constraints.NotBlank String shippingAddress,
            @jakarta.validation.constraints.NotBlank String recipientName,
            @jakarta.validation.constraints.NotBlank String recipientPhone,
            @jakarta.validation.constraints.NotNull PaymentMethod paymentMethod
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
}
