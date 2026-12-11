package dev.springbox.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.springbox.order.cart.CartStore;
import dev.springbox.order.client.CatalogClient;
import dev.springbox.order.client.CatalogClient.CatalogMedia;
import dev.springbox.order.client.CatalogClient.CatalogProduct;
import dev.springbox.order.outbox.OutboxEventEntity;
import dev.springbox.order.outbox.OutboxEventRepository;
import dev.springbox.order.outbox.OutboxStatus;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class OrderIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CartStore cartStore;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private CatalogClient catalogClient;

    private UUID product1Id;
    private UUID product2Id;
    private CatalogProduct product1;
    private CatalogProduct product2;

    @BeforeEach
    void setUp() {
        product1Id = UUID.randomUUID();
        product2Id = UUID.randomUUID();

        product1 = new CatalogProduct(
                product1Id,
                "seller-1",
                UUID.randomUUID(),
                "Spring Box Mechanical Keyboard",
                "spring-box-mechanical-keyboard",
                "Hot-swappable RGB keyboard",
                new BigDecimal("3500.00"),
                "UAH",
                10,
                "ACTIVE",
                List.of(new CatalogMedia(UUID.randomUUID(), "k1", "https://example.com/kb.jpg", "IMAGE", true, 0))
        );

        product2 = new CatalogProduct(
                product2Id,
                "seller-2",
                UUID.randomUUID(),
                "USB-C Hub",
                "usb-c-hub",
                "7-in-1 hub",
                new BigDecimal("1200.00"),
                "UAH",
                5,
                "ACTIVE",
                List.of()
        );

        when(catalogClient.getProduct(product1Id)).thenReturn(product1);
        when(catalogClient.getProduct(product2Id)).thenReturn(product2);

        cartStore.clearCart("buyer-cart");
        cartStore.clearCart("buyer-idemp");
        cartStore.clearCart("buyer-conflict");
        cartStore.clearCart("buyer-cancel");
        cartStore.clearCart("buyer-seller-flow");
        cartStore.clearCart("buyer-payment-ok");
        cartStore.clearCart("buyer-payment-fail");
    }

    @Test
    void cartAddGetDeleteAndClear() throws Exception {
        mockMvc.perform(put("/api/v1/cart/items/{productId}", product1Id)
                        .with(jwt().jwt(j -> j.subject("buyer-cart"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 2}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.totalAmount").value(7000.00));

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product2Id)
                        .with(jwt().jwt(j -> j.subject("buyer-cart"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.totalItems").value(3));

        mockMvc.perform(get("/api/v1/cart")
                        .with(jwt().jwt(j -> j.subject("buyer-cart"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2));

        mockMvc.perform(delete("/api/v1/cart/items/{productId}", product2Id)
                        .with(jwt().jwt(j -> j.subject("buyer-cart"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.totalItems").value(2));

        mockMvc.perform(delete("/api/v1/cart")
                        .with(jwt().jwt(j -> j.subject("buyer-cart"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/cart")
                        .with(jwt().jwt(j -> j.subject("buyer-cart"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void idempotentCheckoutCreatesOnceAndReplaysSameOrder() throws Exception {
        doNothing().when(catalogClient).reserveStock(any(), anyList());

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product1Id)
                        .with(jwt().jwt(j -> j.subject("buyer-idemp"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 2}
                                """))
                .andExpect(status().isOk());

        String idempotencyKey = UUID.randomUUID().toString();
        String checkoutBody = """
                {
                  "shippingAddress": "Kyiv, Khreshchatyk 1",
                  "recipientName": "Ivan Franko",
                  "recipientPhone": "+380501112233",
                  "paymentMethod": "ONLINE_TEST"
                }
                """;

        String firstResponse = mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-idemp").tokenValue("tok-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.totalAmount").value(7000.00))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode firstJson = objectMapper.readTree(firstResponse);
        String orderId = firstJson.get("id").asText();

        // Replay with same Idempotency-Key even though cart is now empty
        String secondResponse = mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-idemp").tokenValue("tok-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertEquals(orderId, objectMapper.readTree(secondResponse).get("id").asText());
        verify(catalogClient, times(1)).reserveStock(eq("tok-1"), anyList());

        List<OutboxEventEntity> outboxEvents = outboxEventRepository.findByAggregateIdOrderByCreatedAtAsc(UUID.fromString(orderId));
        assertEquals(1, outboxEvents.size());
        OutboxEventEntity createdEvent = outboxEvents.getFirst();
        assertEquals("ORDER", createdEvent.getAggregateType());
        assertEquals("OrderCreated", createdEvent.getEventType());
        assertEquals(OutboxStatus.PENDING, createdEvent.getStatus());
        JsonNode payload = objectMapper.readTree(createdEvent.getPayloadJson());
        assertEquals(orderId, payload.get("orderId").asText());
        assertEquals("buyer-idemp", payload.get("buyerSub").asText());
        assertEquals("PENDING_PAYMENT", payload.get("status").asText());
        assertEquals(1, payload.get("items").size());
    }

    @Test
    void stockConflictReturns409AndKeepsCart() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient stock"))
                .when(catalogClient).reserveStock(any(), anyList());

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product1Id)
                        .with(jwt().jwt(j -> j.subject("buyer-conflict"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 99}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-conflict").tokenValue("tok-conflict"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shippingAddress": "Lviv, Svobody 10",
                                  "recipientName": "Lesya Ukrainka",
                                  "recipientPhone": "+380671112233",
                                  "paymentMethod": "CASH_ON_DELIVERY"
                                }
                                """))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/cart")
                        .with(jwt().jwt(j -> j.subject("buyer-conflict"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test
    void orderCancelReleasesStock() throws Exception {
        doNothing().when(catalogClient).reserveStock(any(), anyList());
        doNothing().when(catalogClient).releaseStock(any(), anyList());

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product1Id)
                        .with(jwt().jwt(j -> j.subject("buyer-cancel"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 1}
                                """))
                .andExpect(status().isOk());

        String createResp = mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-cancel").tokenValue("tok-cancel"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shippingAddress": "Odesa, Deribasivska 5",
                                  "recipientName": "Taras Shevchenko",
                                  "recipientPhone": "+380931112233",
                                  "paymentMethod": "CASH_ON_DELIVERY"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("NEW"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String orderId = objectMapper.readTree(createResp).get("id").asText();

        mockMvc.perform(post("/api/v1/orders/{id}/cancel", orderId)
                        .with(jwt().jwt(j -> j.subject("buyer-cancel").tokenValue("tok-cancel"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        verify(catalogClient, times(1)).releaseStock(eq("tok-cancel"), anyList());

        // Second cancel returns 409 Conflict
        mockMvc.perform(post("/api/v1/orders/{id}/cancel", orderId)
                        .with(jwt().jwt(j -> j.subject("buyer-cancel").tokenValue("tok-cancel"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isConflict());

        List<OutboxEventEntity> outboxEvents = outboxEventRepository.findByAggregateIdOrderByCreatedAtAsc(UUID.fromString(orderId));
        assertEquals(2, outboxEvents.size());
        assertEquals("OrderCreated", outboxEvents.get(0).getEventType());
        assertEquals("OrderCancelled", outboxEvents.get(1).getEventType());
        assertEquals(OutboxStatus.PENDING, outboxEvents.get(1).getStatus());
        JsonNode cancelPayload = objectMapper.readTree(outboxEvents.get(1).getPayloadJson());
        assertEquals("CANCELLED", cancelPayload.get("status").asText());
    }

    @Test
    void sellerCanListAndUpdateOrderStatusButBuyerCannot() throws Exception {
        doNothing().when(catalogClient).reserveStock(any(), anyList());

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product1Id)
                        .with(jwt().jwt(j -> j.subject("buyer-seller-flow"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 1}
                                """))
                .andExpect(status().isOk());

        String createResp = mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-seller-flow").tokenValue("tok-sf"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shippingAddress": "Kharkiv, Sumska 20",
                                  "recipientName": "Hryhorii Skovoroda",
                                  "recipientPhone": "+380991112233",
                                  "paymentMethod": "ONLINE_TEST"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

        String orderId = objectMapper.readTree(createResp).get("id").asText();

        mockMvc.perform(get("/api/v1/orders/my")
                        .with(jwt().jwt(j -> j.subject("buyer-seller-flow"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(get("/api/v1/orders/{id}", orderId)
                        .with(jwt().jwt(j -> j.subject("buyer-seller-flow"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(orderId));

        // Buyer forbidden from seller endpoint
        mockMvc.perform(get("/api/v1/seller/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-seller-flow"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isForbidden());

        // Seller-1 sees the order and updates status
        mockMvc.perform(get("/api/v1/seller/orders")
                        .with(jwt().jwt(j -> j.subject("seller-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(orderId));

        mockMvc.perform(patch("/api/v1/seller/orders/{id}/status", orderId)
                        .with(jwt().jwt(j -> j.subject("seller-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "SHIPPED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));
    }

    @Test
    void onlineTestPaymentSucceededTransitionsPendingPaymentToPaid() throws Exception {
        doNothing().when(catalogClient).reserveStock(any(), anyList());

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product1Id)
                        .with(jwt().jwt(j -> j.subject("buyer-payment-ok"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 1}
                                """))
                .andExpect(status().isOk());

        String createResp = mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-payment-ok").tokenValue("tok-pay-ok"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shippingAddress": "Kyiv, Peremohy 10",
                                  "recipientName": "Olena Pchilka",
                                  "recipientPhone": "+380501234567",
                                  "paymentMethod": "ONLINE_TEST"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String orderId = objectMapper.readTree(createResp).get("id").asText();

        mockMvc.perform(post("/api/v1/orders/{id}/payment-result", orderId)
                        .with(jwt().jwt(j -> j.subject("buyer-payment-ok").tokenValue("tok-pay-ok"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"succeeded": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));

        List<OutboxEventEntity> outboxEvents =
                outboxEventRepository.findByAggregateIdOrderByCreatedAtAsc(UUID.fromString(orderId));
        assertEquals(2, outboxEvents.size());
        assertEquals("OrderCreated", outboxEvents.get(0).getEventType());
        assertEquals("OrderPaid", outboxEvents.get(1).getEventType());
    }

    @Test
    void onlineTestPaymentFailedReleasesStockAndCancelsOrder() throws Exception {
        doNothing().when(catalogClient).reserveStock(any(), anyList());
        doNothing().when(catalogClient).releaseStock(any(), anyList());

        mockMvc.perform(put("/api/v1/cart/items/{productId}", product2Id)
                        .with(jwt().jwt(j -> j.subject("buyer-payment-fail"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 2}
                                """))
                .andExpect(status().isOk());

        String createResp = mockMvc.perform(post("/api/v1/orders")
                        .with(jwt().jwt(j -> j.subject("buyer-payment-fail").tokenValue("tok-pay-fail"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shippingAddress": "Dnipro, Yavornytskoho 1",
                                  "recipientName": "Mykola Lysenko",
                                  "recipientPhone": "+380671234567",
                                  "paymentMethod": "ONLINE_TEST"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String orderId = objectMapper.readTree(createResp).get("id").asText();

        mockMvc.perform(post("/api/v1/orders/{id}/payment-result", orderId)
                        .with(jwt().jwt(j -> j.subject("buyer-payment-fail").tokenValue("tok-pay-fail"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"succeeded": false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        verify(catalogClient, times(1)).releaseStock(eq("tok-pay-fail"), anyList());

        List<OutboxEventEntity> outboxEvents =
                outboxEventRepository.findByAggregateIdOrderByCreatedAtAsc(UUID.fromString(orderId));
        assertEquals(2, outboxEvents.size());
        assertEquals("OrderCreated", outboxEvents.get(0).getEventType());
        assertEquals("OrderCancelled", outboxEvents.get(1).getEventType());
    }

    @Test
    void orderStreamReturnsEventStreamWhenAuthenticated() throws Exception {
        mockMvc.perform(get("/api/v1/orders/stream")
                        .with(jwt().jwt(j -> j.subject("buyer-stream"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));
    }
}
