package dev.springbox.interaction.model;

import java.util.UUID;

public record LikeResponse(
        UUID productId,
        boolean liked,
        long likesCount
) {
}
