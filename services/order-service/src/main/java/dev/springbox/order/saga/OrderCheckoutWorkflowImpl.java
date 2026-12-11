package dev.springbox.order.saga;

import io.temporal.activity.ActivityOptions;
import io.temporal.common.RetryOptions;
import io.temporal.workflow.Workflow;
import java.time.Duration;
import java.util.UUID;

public class OrderCheckoutWorkflowImpl implements OrderCheckoutWorkflow {

    private static final Duration PAYMENT_TIMEOUT = Duration.ofMinutes(15);

    private final OrderCheckoutActivities activities = Workflow.newActivityStub(
            OrderCheckoutActivities.class,
            ActivityOptions.newBuilder()
                    .setStartToCloseTimeout(Duration.ofSeconds(30))
                    .setRetryOptions(RetryOptions.newBuilder()
                            .setMaximumAttempts(3)
                            .build())
                    .build()
    );

    private Boolean paymentSucceeded;

    @Override
    public void execute(UUID orderId) {
        boolean signaled = Workflow.await(PAYMENT_TIMEOUT, () -> paymentSucceeded != null);
        if (signaled && Boolean.TRUE.equals(paymentSucceeded)) {
            activities.confirmOrder(orderId);
        } else {
            activities.compensateOrder(orderId);
        }
    }

    @Override
    public void paymentSucceeded() {
        this.paymentSucceeded = Boolean.TRUE;
    }

    @Override
    public void paymentFailed() {
        this.paymentSucceeded = Boolean.FALSE;
    }
}
