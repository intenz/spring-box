package dev.springbox.interaction.controller;

import dev.springbox.interaction.model.CreateReviewRequest;
import dev.springbox.interaction.model.LikeResponse;
import dev.springbox.interaction.model.ProductStatsResource;
import dev.springbox.interaction.model.ReviewResource;
import dev.springbox.interaction.store.InteractionStore;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/interactions/products/{productId}")
public class InteractionController {

    private static final String TOPIC_CATALOG_INTERACTIONS = "catalog.interactions";

    private final InteractionStore interactionStore;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider;
    private final ObjectMapper objectMapper;
    private final boolean kafkaEnabled;

    public InteractionController(
            InteractionStore interactionStore,
            ObjectProvider<KafkaTemplate<String, String>> kafkaTemplateProvider,
            ObjectMapper objectMapper,
            @Value("${app.kafka.enabled:false}") boolean kafkaEnabled
    ) {
        this.interactionStore = interactionStore;
        this.kafkaTemplateProvider = kafkaTemplateProvider;
        this.objectMapper = objectMapper;
        this.kafkaEnabled = kafkaEnabled;
    }

    @GetMapping("/stats")
    public ProductStatsResource getStats(
            @PathVariable UUID productId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String userSub = jwt != null ? jwt.getSubject() : null;
        return interactionStore.getStats(productId, userSub);
    }

    @PostMapping("/view")
    public ResponseEntity<Void> recordView(@PathVariable UUID productId) {
        KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaEnabled && kafkaTemplate != null) {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventType", "ProductViewed",
                    "productId", productId.toString(),
                    "occurredAt", Instant.now().toString()
            ));
            kafkaTemplate.send(TOPIC_CATALOG_INTERACTIONS, productId.toString(), payload);
        } else {
            interactionStore.recordView(productId);
        }
        return ResponseEntity.accepted().build();
    }

    @PostMapping("/like")
    public LikeResponse toggleLike(
            @PathVariable UUID productId,
            @AuthenticationPrincipal Jwt jwt
    ) {
        String userSub = jwt.getSubject();
        boolean liked = interactionStore.toggleLike(productId, userSub);

        KafkaTemplate<String, String> kafkaTemplate = kafkaTemplateProvider.getIfAvailable();
        if (kafkaEnabled && kafkaTemplate != null) {
            String payload = objectMapper.writeValueAsString(Map.of(
                    "eventType", "ProductLiked",
                    "productId", productId.toString(),
                    "userSub", userSub,
                    "liked", liked,
                    "occurredAt", Instant.now().toString()
            ));
            kafkaTemplate.send(TOPIC_CATALOG_INTERACTIONS, productId.toString(), payload);
        }

        long likesCount = interactionStore.getStats(productId, userSub).likesCount();
        return new LikeResponse(productId, liked, likesCount);
    }

    @GetMapping("/reviews")
    public List<ReviewResource> getReviews(@PathVariable UUID productId) {
        return interactionStore.getReviews(productId);
    }

    @PostMapping("/reviews")
    public ResponseEntity<ReviewResource> addReview(
            @PathVariable UUID productId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateReviewRequest request
    ) {
        String userSub = jwt.getSubject();
        String authorName = resolveAuthorName(jwt, userSub);
        ReviewResource created = interactionStore.addReview(
                productId,
                userSub,
                authorName,
                request.rating(),
                request.comment()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    private String resolveAuthorName(Jwt jwt, String fallback) {
        String name = jwt.getClaimAsString("name");
        if (name != null && !name.isBlank()) {
            return name;
        }
        String email = jwt.getClaimAsString("email");
        if (email != null && !email.isBlank()) {
            return email;
        }
        String username = jwt.getClaimAsString("cognito:username");
        if (username != null && !username.isBlank()) {
            return username;
        }
        return fallback;
    }
}
