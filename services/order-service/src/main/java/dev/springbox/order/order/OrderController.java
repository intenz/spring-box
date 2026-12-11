package dev.springbox.order.order;

import dev.springbox.order.order.OrderService.CreateOrderRequest;
import dev.springbox.order.order.OrderService.CreateOrderResult;
import dev.springbox.order.order.OrderService.OrderResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderEventStreamService orderEventStreamService;

    public OrderController(OrderService orderService, OrderEventStreamService orderEventStreamService) {
        this.orderService = orderService;
        this.orderEventStreamService = orderEventStreamService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> createOrder(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        CreateOrderResult result = orderService.createOrder(
                jwt.getSubject(),
                jwt.getTokenValue(),
                idempotencyKey,
                request
        );
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.order());
    }

    @GetMapping("/my")
    public List<OrderResponse> getMyOrders(@AuthenticationPrincipal Jwt jwt) {
        return orderService.getMyOrders(jwt.getSubject());
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamOrders(@AuthenticationPrincipal Jwt jwt) {
        return orderEventStreamService.subscribe(jwt.getSubject());
    }

    @GetMapping("/{id}")
    public OrderResponse getOrder(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PathVariable UUID id
    ) {
        return orderService.getOrder(id, jwt.getSubject(), isAdmin(authentication));
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancelOrder(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PathVariable UUID id
    ) {
        return orderService.cancelOrder(id, jwt.getSubject(), isAdmin(authentication), jwt.getTokenValue());
    }

    @PostMapping("/{id}/payment-result")
    public OrderResponse handlePaymentResult(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PathVariable UUID id,
            @RequestBody PaymentResultRequest request
    ) {
        return orderService.handlePaymentResult(
                id,
                request.succeeded(),
                jwt.getSubject(),
                isAdmin(authentication),
                jwt.getTokenValue()
        );
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public record PaymentResultRequest(boolean succeeded) {
    }
}
