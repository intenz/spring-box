package dev.springbox.order.saga;

import io.temporal.activity.ActivityInterface;
import io.temporal.activity.ActivityMethod;
import java.util.UUID;

@ActivityInterface
public interface OrderCheckoutActivities {

    @ActivityMethod
    void confirmOrder(UUID orderId);

    @ActivityMethod
    void compensateOrder(UUID orderId);
}
