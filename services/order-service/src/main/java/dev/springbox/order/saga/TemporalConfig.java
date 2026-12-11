package dev.springbox.order.saga;

import io.temporal.client.WorkflowClient;
import io.temporal.client.WorkflowOptions;
import io.temporal.serviceclient.WorkflowServiceStubs;
import io.temporal.serviceclient.WorkflowServiceStubsOptions;
import io.temporal.worker.Worker;
import io.temporal.worker.WorkerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.temporal.enabled", havingValue = "true")
public class TemporalConfig {

    @Bean(destroyMethod = "shutdown")
    public WorkflowServiceStubs workflowServiceStubs(
            @Value("${app.temporal.target:localhost:7233}") String target
    ) {
        return WorkflowServiceStubs.newServiceStubs(
                WorkflowServiceStubsOptions.newBuilder()
                        .setTarget(target)
                        .build()
        );
    }

    @Bean
    public WorkflowClient workflowClient(WorkflowServiceStubs serviceStubs) {
        return WorkflowClient.newInstance(serviceStubs);
    }

    @Bean
    public WorkerFactory workerFactory(
            WorkflowClient workflowClient,
            OrderCheckoutActivitiesImpl activities,
            @Value("${app.temporal.task-queue:order-checkout-queue}") String taskQueue
    ) {
        WorkerFactory factory = WorkerFactory.newInstance(workflowClient);
        Worker worker = factory.newWorker(taskQueue);
        worker.registerWorkflowImplementationTypes(OrderCheckoutWorkflowImpl.class);
        worker.registerActivitiesImplementations(activities);
        return factory;
    }

    @Bean
    public SmartLifecycle temporalWorkerLifecycle(WorkerFactory workerFactory) {
        return new SmartLifecycle() {
            private volatile boolean running;

            @Override
            public void start() {
                workerFactory.start();
                running = true;
            }

            @Override
            public void stop() {
                workerFactory.shutdown();
                running = false;
            }

            @Override
            public boolean isRunning() {
                return running;
            }
        };
    }

    @Bean
    public OrderSagaStarter orderSagaStarter(
            WorkflowClient workflowClient,
            @Value("${app.temporal.task-queue:order-checkout-queue}") String taskQueue
    ) {
        return orderId -> {
            OrderCheckoutWorkflow workflow = workflowClient.newWorkflowStub(
                    OrderCheckoutWorkflow.class,
                    WorkflowOptions.newBuilder()
                            .setWorkflowId("order-checkout-" + orderId)
                            .setTaskQueue(taskQueue)
                            .build()
            );
            WorkflowClient.start(workflow::execute, orderId);
        };
    }

    @FunctionalInterface
    public interface OrderSagaStarter {
        void startCheckoutSaga(java.util.UUID orderId);
    }
}
