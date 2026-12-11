package dev.springbox.order.saga;

import io.temporal.workflow.SignalMethod;
import io.temporal.workflow.WorkflowInterface;
import io.temporal.workflow.WorkflowMethod;
import java.util.UUID;

@WorkflowInterface
public interface OrderCheckoutWorkflow {

    @WorkflowMethod
    void execute(UUID orderId);

    @SignalMethod
    void paymentSucceeded();

    @SignalMethod
    void paymentFailed();
}
