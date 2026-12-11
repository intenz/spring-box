package dev.springbox.payment.payment;

import dev.springbox.payment.payment.PaymentService.CreatePaymentIntentRequest;
import dev.springbox.payment.payment.PaymentService.CreatePaymentIntentResult;
import dev.springbox.payment.payment.PaymentService.PaymentResource;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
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

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping("/intents")
    public ResponseEntity<PaymentResource> createIntent(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreatePaymentIntentRequest request
    ) {
        CreatePaymentIntentResult result = paymentService.createIntent(
                jwt.getSubject(),
                idempotencyKey,
                request
        );
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.payment());
    }

    @GetMapping("/order/{orderId}")
    public PaymentResource getByOrderId(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PathVariable UUID orderId
    ) {
        return paymentService.getByOrderId(orderId, jwt.getSubject(), isAdmin(authentication));
    }

    @PostMapping("/{id}/confirm")
    public PaymentResource confirm(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PathVariable UUID id
    ) {
        return paymentService.confirm(id, jwt.getSubject(), isAdmin(authentication), jwt.getTokenValue());
    }

    @PostMapping("/{id}/fail")
    public PaymentResource fail(
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication,
            @PathVariable UUID id
    ) {
        return paymentService.fail(id, jwt.getSubject(), isAdmin(authentication), jwt.getTokenValue());
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
