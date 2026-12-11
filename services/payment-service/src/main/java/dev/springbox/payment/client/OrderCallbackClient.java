package dev.springbox.payment.client;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class OrderCallbackClient {

    private final RestClient restClient;

    public OrderCallbackClient(@Value("${app.order.base-url:http://localhost:8083}") String baseUrl) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public void notifyPaymentResult(UUID orderId, boolean succeeded, String bearerToken) {
        var requestSpec = restClient.post()
                .uri("/api/v1/orders/{orderId}/payment-result", orderId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new PaymentResultRequest(succeeded));
        if (bearerToken != null && !bearerToken.isBlank()) {
            requestSpec.header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken);
        }
        requestSpec.retrieve().toBodilessEntity();
    }

    public record PaymentResultRequest(boolean succeeded) {
    }
}
