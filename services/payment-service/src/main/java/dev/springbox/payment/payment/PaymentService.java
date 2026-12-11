package dev.springbox.payment.payment;

import dev.springbox.payment.client.OrderCallbackClient;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
public class PaymentService {

    public static final String PAYMENT_EVENTS_TOPIC = "payment.events";
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final OrderCallbackClient orderCallbackClient;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectMapper objectMapper;
    private final boolean kafkaEnabled;

    public PaymentService(
            PaymentRepository paymentRepository,
            OrderCallbackClient orderCallbackClient,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            ObjectMapper objectMapper,
            @Value("${app.kafka.enabled:false}") boolean kafkaEnabled
    ) {
        this.paymentRepository = paymentRepository;
        this.orderCallbackClient = orderCallbackClient;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.objectMapper = objectMapper;
        this.kafkaEnabled = kafkaEnabled;
    }

    @Transactional
    public CreatePaymentIntentResult createIntent(
            String buyerSub,
            String idempotencyKey,
            CreatePaymentIntentRequest request
    ) {
        String normalizedKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey.trim()
                : null;

        if (normalizedKey != null) {
            Optional<PaymentEntity> byKey = paymentRepository.findByBuyerSubAndIdempotencyKey(buyerSub, normalizedKey);
            if (byKey.isPresent()) {
                return new CreatePaymentIntentResult(toResource(byKey.get()), false);
            }
        }

        Optional<PaymentEntity> byOrder = paymentRepository.findByOrderId(request.orderId());
        if (byOrder.isPresent()) {
            PaymentEntity existing = byOrder.get();
            if (existing.getBuyerSub().equals(buyerSub)) {
                return new CreatePaymentIntentResult(toResource(existing), false);
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment intent already exists for order");
        }

        PaymentEntity entity = new PaymentEntity();
        entity.setOrderId(request.orderId());
        entity.setBuyerSub(buyerSub);
        entity.setAmount(request.amount());
        entity.setCurrency(request.currency().trim().toUpperCase());
        entity.setStatus(PaymentStatus.PENDING);
        entity.setIdempotencyKey(normalizedKey);

        PaymentEntity saved = paymentRepository.save(entity);
        return new CreatePaymentIntentResult(toResource(saved), true);
    }

    @Transactional(readOnly = true)
    public PaymentResource getByOrderId(UUID orderId, String callerSub, boolean isAdmin) {
        PaymentEntity payment = paymentRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found for order"));
        verifyAccess(payment, callerSub, isAdmin);
        return toResource(payment);
    }

    @Transactional
    public PaymentResource confirm(UUID paymentId, String callerSub, boolean isAdmin, String bearerToken) {
        PaymentEntity payment = findAndVerifyAccess(paymentId, callerSub, isAdmin);
        if (payment.getStatus() == PaymentStatus.SUCCEEDED) {
            return toResource(payment);
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Payment cannot be confirmed from status " + payment.getStatus()
            );
        }

        payment.setStatus(PaymentStatus.SUCCEEDED);
        PaymentEntity saved = paymentRepository.save(payment);

        orderCallbackClient.notifyPaymentResult(saved.getOrderId(), true, bearerToken);
        publishEvent("PaymentSucceeded", saved);
        return toResource(saved);
    }

    @Transactional
    public PaymentResource fail(UUID paymentId, String callerSub, boolean isAdmin, String bearerToken) {
        PaymentEntity payment = findAndVerifyAccess(paymentId, callerSub, isAdmin);
        if (payment.getStatus() == PaymentStatus.FAILED) {
            return toResource(payment);
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Payment cannot be failed from status " + payment.getStatus()
            );
        }

        payment.setStatus(PaymentStatus.FAILED);
        PaymentEntity saved = paymentRepository.save(payment);

        orderCallbackClient.notifyPaymentResult(saved.getOrderId(), false, bearerToken);
        publishEvent("PaymentFailed", saved);
        return toResource(saved);
    }

    private PaymentEntity findAndVerifyAccess(UUID paymentId, String callerSub, boolean isAdmin) {
        PaymentEntity payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment not found"));
        verifyAccess(payment, callerSub, isAdmin);
        return payment;
    }

    private void verifyAccess(PaymentEntity payment, String callerSub, boolean isAdmin) {
        if (!isAdmin && !payment.getBuyerSub().equals(callerSub)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Access denied to payment");
        }
    }

    private void publishEvent(String eventType, PaymentEntity payment) {
        if (!kafkaEnabled) {
            return;
        }
        KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaTemplate == null) {
            return;
        }
        try {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventType", eventType,
                    "paymentId", payment.getId().toString(),
                    "orderId", payment.getOrderId().toString(),
                    "buyerSub", payment.getBuyerSub(),
                    "amount", payment.getAmount(),
                    "currency", payment.getCurrency(),
                    "status", payment.getStatus().name(),
                    "occurredAt", Instant.now().toString()
            ));
            kafkaTemplate.send(PAYMENT_EVENTS_TOPIC, payment.getOrderId().toString(), payload)
                    .get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            log.warn("Failed to publish {} for payment {}: {}", eventType, payment.getId(), ex.getMessage());
            if (ex instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private PaymentResource toResource(PaymentEntity entity) {
        return new PaymentResource(
                entity.getId(),
                entity.getOrderId(),
                entity.getBuyerSub(),
                entity.getAmount(),
                entity.getCurrency(),
                entity.getStatus(),
                entity.getIdempotencyKey(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }

    public record CreatePaymentIntentRequest(
            @NotNull UUID orderId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank String currency
    ) {
    }

    public record PaymentResource(
            UUID id,
            UUID orderId,
            String buyerSub,
            BigDecimal amount,
            String currency,
            PaymentStatus status,
            String idempotencyKey,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CreatePaymentIntentResult(PaymentResource payment, boolean created) {
    }
}
