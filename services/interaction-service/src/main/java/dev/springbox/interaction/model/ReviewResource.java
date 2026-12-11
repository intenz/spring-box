package dev.springbox.interaction.model;

import java.time.Instant;
import java.util.UUID;

public record ReviewResource(
        UUID reviewId,
        UUID productId,
        String userSub,
        String authorName,
        int rating,
        String comment,
        Instant createdAt
) {
}
