package dev.springbox.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.springbox.payment.client.OrderCallbackClient;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class PaymentIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private OrderCallbackClient orderCallbackClient;

    @Test
    void idempotentIntentCreationAndConfirmFlow() throws Exception {
        UUID orderId = UUID.randomUUID();
        String idempotencyKey = "idem-" + orderId;
        String body = """
                {
                  "orderId": "%s",
                  "amount": 3500.00,
                  "currency": "UAH"
                }
                """.formatted(orderId);

        MvcResult first = mockMvc.perform(post("/api/v1/payments/intents")
                        .with(jwt().jwt(j -> j.subject("buyer-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value(orderId.toString()))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.amount").value(3500.00))
                .andReturn();

        JsonNode firstJson = objectMapper.readTree(first.getResponse().getContentAsString());
        String paymentId = firstJson.get("id").asText();

        MvcResult second = mockMvc.perform(post("/api/v1/payments/intents")
                        .with(jwt().jwt(j -> j.subject("buyer-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode secondJson = objectMapper.readTree(second.getResponse().getContentAsString());
        assertEquals(paymentId, secondJson.get("id").asText());

        doNothing().when(orderCallbackClient).notifyPaymentResult(eq(orderId), eq(true), anyString());

        mockMvc.perform(post("/api/v1/payments/{id}/confirm", paymentId)
                        .with(jwt().jwt(j -> j.subject("buyer-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCEEDED"));

        verify(orderCallbackClient).notifyPaymentResult(eq(orderId), eq(true), anyString());
    }

    @Test
    void failPaymentTriggersNegativeOrderCallback() throws Exception {
        UUID orderId = UUID.randomUUID();
        String body = """
                {
                  "orderId": "%s",
                  "amount": 1200.00,
                  "currency": "UAH"
                }
                """.formatted(orderId);

        MvcResult created = mockMvc.perform(post("/api/v1/payments/intents")
                        .with(jwt().jwt(j -> j.subject("buyer-fail"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        String paymentId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        doNothing().when(orderCallbackClient).notifyPaymentResult(eq(orderId), eq(false), anyString());

        mockMvc.perform(post("/api/v1/payments/{id}/fail", paymentId)
                        .with(jwt().jwt(j -> j.subject("buyer-fail"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"));

        verify(orderCallbackClient).notifyPaymentResult(eq(orderId), eq(false), anyString());
    }

    @Test
    void nonOwnerReceivesForbidden() throws Exception {
        UUID orderId = UUID.randomUUID();
        String body = """
                {
                  "orderId": "%s",
                  "amount": 500.00,
                  "currency": "UAH"
                }
                """.formatted(orderId);

        MvcResult created = mockMvc.perform(post("/api/v1/payments/intents")
                        .with(jwt().jwt(j -> j.subject("owner-buyer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();

        String paymentId = objectMapper.readTree(created.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/payments/order/{orderId}", orderId)
                        .with(jwt().jwt(j -> j.subject("other-buyer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/payments/{id}/confirm", paymentId)
                        .with(jwt().jwt(j -> j.subject("other-buyer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/payments/{id}/fail", paymentId)
                        .with(jwt().jwt(j -> j.subject("other-buyer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isForbidden());
    }
}
