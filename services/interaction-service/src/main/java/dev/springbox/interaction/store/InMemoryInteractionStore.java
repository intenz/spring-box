package dev.springbox.interaction.store;

import dev.springbox.interaction.model.ProductStatsResource;
import dev.springbox.interaction.model.ReviewResource;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.interactions.storage", havingValue = "memory")
public class InMemoryInteractionStore implements InteractionStore {

    private final ConcurrentHashMap<UUID, AtomicLong> views = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Set<String>> likes = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<ReviewResource>> reviews = new ConcurrentHashMap<>();

    @Override
    public void recordView(UUID productId) {
        views.computeIfAbsent(productId, id -> new AtomicLong(0)).incrementAndGet();
    }

    @Override
    public boolean toggleLike(UUID productId, String userSub) {
        Set<String> productLikes = likes.computeIfAbsent(productId, id -> ConcurrentHashMap.newKeySet());
        if (productLikes.add(userSub)) {
            return true;
        }
        productLikes.remove(userSub);
        return false;
    }

    @Override
    public ReviewResource addReview(UUID productId, String userSub, String authorName, int rating, String comment) {
        ReviewResource review = new ReviewResource(
                UUID.randomUUID(),
                productId,
                userSub,
                authorName,
                rating,
                comment,
                Instant.now()
        );
        reviews.computeIfAbsent(productId, id -> new CopyOnWriteArrayList<>()).add(0, review);
        return review;
    }

    @Override
    public List<ReviewResource> getReviews(UUID productId) {
        return List.copyOf(reviews.getOrDefault(productId, new CopyOnWriteArrayList<>()));
    }

    @Override
    public ProductStatsResource getStats(UUID productId, String nullableUserSub) {
        long viewsCount = views.getOrDefault(productId, new AtomicLong(0)).get();
        Set<String> productLikes = likes.getOrDefault(productId, Set.of());
        long likesCount = productLikes.size();
        boolean likedByMe = nullableUserSub != null && productLikes.contains(nullableUserSub);

        List<ReviewResource> productReviews = reviews.getOrDefault(productId, new CopyOnWriteArrayList<>());
        long reviewsCount = productReviews.size();
        double averageRating = productReviews.stream()
                .mapToInt(ReviewResource::rating)
                .average()
                .orElse(0.0);

        return new ProductStatsResource(productId, viewsCount, likesCount, averageRating, reviewsCount, likedByMe);
    }
}
