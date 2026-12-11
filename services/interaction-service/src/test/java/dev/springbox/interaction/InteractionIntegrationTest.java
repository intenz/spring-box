package dev.springbox.interaction;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {
        "app.interactions.storage=memory",
        "app.kafka.enabled=false"
})
@AutoConfigureMockMvc
class InteractionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicStatsAndViewIncrementWorkWithoutAuth() throws Exception {
        UUID productId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/interactions/products/{id}/stats", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(productId.toString()))
                .andExpect(jsonPath("$.viewsCount").value(0))
                .andExpect(jsonPath("$.likesCount").value(0))
                .andExpect(jsonPath("$.reviewsCount").value(0))
                .andExpect(jsonPath("$.averageRating").value(0.0))
                .andExpect(jsonPath("$.likedByMe").value(false));

        mockMvc.perform(post("/api/v1/interactions/products/{id}/view", productId))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(post("/api/v1/interactions/products/{id}/view", productId))
                .andExpect(status().is2xxSuccessful());

        mockMvc.perform(get("/api/v1/interactions/products/{id}/stats", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewsCount").value(2));
    }

    @Test
    void unauthenticatedLikeAndReviewReturn401() throws Exception {
        UUID productId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/interactions/products/{id}/like", productId))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/interactions/products/{id}/reviews", productId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rating": 5, "comment": "Great product!"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedLikeToggleUpdatesStatsAndLikedByMe() throws Exception {
        UUID productId = UUID.randomUUID();

        // Like
        mockMvc.perform(post("/api/v1/interactions/products/{id}/like", productId)
                        .with(jwt().jwt(j -> j.subject("buyer-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liked").value(true))
                .andExpect(jsonPath("$.likesCount").value(1));

        // Stats for buyer-1 -> likedByMe = true
        mockMvc.perform(get("/api/v1/interactions/products/{id}/stats", productId)
                        .with(jwt().jwt(j -> j.subject("buyer-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likesCount").value(1))
                .andExpect(jsonPath("$.likedByMe").value(true));

        // Stats for anonymous -> likedByMe = false
        mockMvc.perform(get("/api/v1/interactions/products/{id}/stats", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.likesCount").value(1))
                .andExpect(jsonPath("$.likedByMe").value(false));

        // Unlike
        mockMvc.perform(post("/api/v1/interactions/products/{id}/like", productId)
                        .with(jwt().jwt(j -> j.subject("buyer-1"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liked").value(false))
                .andExpect(jsonPath("$.likesCount").value(0));
    }

    @Test
    void authenticatedReviewCreationAndListingAndValidation() throws Exception {
        UUID productId = UUID.randomUUID();

        // Invalid rating returns 400
        mockMvc.perform(post("/api/v1/interactions/products/{id}/reviews", productId)
                        .with(jwt().jwt(j -> j.subject("buyer-1").claim("name", "Alice")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rating": 6, "comment": "Too high"}
                                """))
                .andExpect(status().isBadRequest());

        // Valid reviews
        mockMvc.perform(post("/api/v1/interactions/products/{id}/reviews", productId)
                        .with(jwt().jwt(j -> j.subject("buyer-1").claim("name", "Alice")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rating": 5, "comment": "Awesome keyboard!"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authorName").value("Alice"))
                .andExpect(jsonPath("$.rating").value(5))
                .andExpect(jsonPath("$.comment").value("Awesome keyboard!"));

        mockMvc.perform(post("/api/v1/interactions/products/{id}/reviews", productId)
                        .with(jwt().jwt(j -> j.subject("buyer-2").claim("name", "Bob")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"rating": 3, "comment": "Decent"}
                                """))
                .andExpect(status().isCreated());

        // Public GET /reviews
        mockMvc.perform(get("/api/v1/interactions/products/{id}/reviews", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].authorName").value("Bob"))
                .andExpect(jsonPath("$[1].authorName").value("Alice"));

        // Stats reflect averageRating=4.0 and reviewsCount=2
        mockMvc.perform(get("/api/v1/interactions/products/{id}/stats", productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewsCount").value(2))
                .andExpect(jsonPath("$.averageRating").value(4.0));
    }
}
