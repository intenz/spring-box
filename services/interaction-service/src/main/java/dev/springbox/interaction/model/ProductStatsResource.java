package dev.springbox.interaction.model;

import java.util.UUID;

public record ProductStatsResource(
        UUID productId,
        long viewsCount,
        long likesCount,
        double averageRating,
        long reviewsCount,
        boolean likedByMe
) {
}
