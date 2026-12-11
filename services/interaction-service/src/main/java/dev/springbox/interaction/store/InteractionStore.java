package dev.springbox.interaction.store;

import dev.springbox.interaction.model.ProductStatsResource;
import dev.springbox.interaction.model.ReviewResource;
import java.util.List;
import java.util.UUID;

public interface InteractionStore {

    void recordView(UUID productId);

    boolean toggleLike(UUID productId, String userSub);

    ReviewResource addReview(UUID productId, String userSub, String authorName, int rating, String comment);

    List<ReviewResource> getReviews(UUID productId);

    ProductStatsResource getStats(UUID productId, String nullableUserSub);
}
