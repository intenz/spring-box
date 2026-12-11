package dev.springbox.order.saga;

import dev.springbox.order.order.OrderService;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.temporal.enabled", havingValue = "true")
public class OrderCheckoutActivitiesImpl implements OrderCheckoutActivities {

    private final OrderService orderService;

    public OrderCheckoutActivitiesImpl(OrderService orderService) {
        this.orderService = orderService;
    }

    @Override
    public void confirmOrder(UUID orderId) {
        orderService.handlePaymentResult(orderId, true, "temporal-saga", true, null);
    }

    @Override
    public void compensateOrder(UUID orderId) {
        orderService.handlePaymentResult(orderId, false, "temporal-saga", true, null);
    }
}
