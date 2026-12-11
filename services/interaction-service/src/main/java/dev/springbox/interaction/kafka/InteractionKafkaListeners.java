package dev.springbox.interaction.kafka;

import dev.springbox.interaction.store.InteractionStore;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class InteractionKafkaListeners {

    private static final Logger log = LoggerFactory.getLogger(InteractionKafkaListeners.class);

    private final InteractionStore interactionStore;
    private final ObjectMapper objectMapper;

    public InteractionKafkaListeners(InteractionStore interactionStore, ObjectMapper objectMapper) {
        this.interactionStore = interactionStore;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "catalog.interactions", groupId = "interaction-service")
    public void onCatalogInteraction(String payload) {
        JsonNode node = objectMapper.readTree(payload);
        String eventType = node.path("eventType").asString("");
        switch (eventType) {
            case "ProductViewed" -> {
                UUID productId = UUID.fromString(node.path("productId").asString());
                interactionStore.recordView(productId);
                log.debug("Recorded ProductViewed via Kafka for product {}", productId);
            }
            case "ProductLiked" -> {
                String productId = node.path("productId").asString("");
                String userSub = node.path("userSub").asString("");
                boolean liked = node.path("liked").asBoolean(false);
                log.debug("Received ProductLiked event for product {} user {} liked={}", productId, userSub, liked);
            }
            default -> log.warn("Ignoring unknown catalog.interactions eventType={}", eventType);
        }
    }

    @KafkaListener(topics = "order.events", groupId = "interaction-service")
    public void onOrderEvent(String payload) {
        JsonNode node = objectMapper.readTree(payload);
        String eventType = node.path("eventType").asString("");
        switch (eventType) {
            case "OrderCreated", "OrderCancelled" -> {
                String orderId = node.path("orderId").asString(node.path("aggregateId").asString(""));
                log.info("Processed order event {} for order {}", eventType, orderId);
            }
            default -> log.warn("Ignoring unknown order.events eventType={}", eventType);
        }
    }
}
