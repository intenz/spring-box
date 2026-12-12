package dev.springbox.payment.dto;

import dev.springbox.payment.payment.PaymentStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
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
