package dev.springbox.interaction.store;

import com.datastax.oss.driver.api.core.CqlSession;
import com.datastax.oss.driver.api.core.cql.PreparedStatement;
import com.datastax.oss.driver.api.core.cql.ResultSet;
import com.datastax.oss.driver.api.core.cql.Row;
import com.datastax.oss.driver.api.core.uuid.Uuids;
import dev.springbox.interaction.model.ProductStatsResource;
import dev.springbox.interaction.model.ReviewResource;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.interactions.storage", havingValue = "cassandra", matchIfMissing = true)
public class CassandraInteractionStore implements InteractionStore {

    private final CqlSession cqlSession;

    private PreparedStatement incrementViewStmt;
    private PreparedStatement incrementLikeStmt;
    private PreparedStatement decrementLikeStmt;
    private PreparedStatement selectStatsStmt;
    private PreparedStatement selectLikeStmt;
    private PreparedStatement insertLikeStmt;
    private PreparedStatement deleteLikeStmt;
    private PreparedStatement insertReviewStmt;
    private PreparedStatement selectReviewsStmt;
    private PreparedStatement selectReviewRatingsStmt;

    public CassandraInteractionStore(CqlSession cqlSession) {
        this.cqlSession = cqlSession;
    }

    @PostConstruct
    void initSchema() {
        cqlSession.execute("""
                CREATE KEYSPACE IF NOT EXISTS interaction_ks
                WITH replication = {'class': 'SimpleStrategy', 'replication_factor': 1}
                """);

        cqlSession.execute("""
                CREATE TABLE IF NOT EXISTS interaction_ks.product_stats (
                    product_id UUID PRIMARY KEY,
                    views_count COUNTER,
                    likes_count COUNTER
                )
                """);

        cqlSession.execute("""
                CREATE TABLE IF NOT EXISTS interaction_ks.product_likes (
                    product_id UUID,
                    user_sub TEXT,
                    created_at TIMESTAMP,
                    PRIMARY KEY (product_id, user_sub)
                )
                """);

        cqlSession.execute("""
                CREATE TABLE IF NOT EXISTS interaction_ks.product_reviews (
                    product_id UUID,
                    review_id TIMEUUID,
                    user_sub TEXT,
                    author_name TEXT,
                    rating INT,
                    comment TEXT,
                    created_at TIMESTAMP,
                    PRIMARY KEY (product_id, review_id)
                ) WITH CLUSTERING ORDER BY (review_id DESC)
                """);

        incrementViewStmt = cqlSession.prepare(
                "UPDATE interaction_ks.product_stats SET views_count = views_count + 1 WHERE product_id = ?"
        );
        incrementLikeStmt = cqlSession.prepare(
                "UPDATE interaction_ks.product_stats SET likes_count = likes_count + 1 WHERE product_id = ?"
        );
        decrementLikeStmt = cqlSession.prepare(
                "UPDATE interaction_ks.product_stats SET likes_count = likes_count - 1 WHERE product_id = ?"
        );
        selectStatsStmt = cqlSession.prepare(
                "SELECT views_count, likes_count FROM interaction_ks.product_stats WHERE product_id = ?"
        );
        selectLikeStmt = cqlSession.prepare(
                "SELECT user_sub FROM interaction_ks.product_likes WHERE product_id = ? AND user_sub = ?"
        );
        insertLikeStmt = cqlSession.prepare(
                "INSERT INTO interaction_ks.product_likes (product_id, user_sub, created_at) VALUES (?, ?, ?)"
        );
        deleteLikeStmt = cqlSession.prepare(
                "DELETE FROM interaction_ks.product_likes WHERE product_id = ? AND user_sub = ?"
        );
        insertReviewStmt = cqlSession.prepare(
                "INSERT INTO interaction_ks.product_reviews (product_id, review_id, user_sub, author_name, rating, comment, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)"
        );
        selectReviewsStmt = cqlSession.prepare(
                "SELECT review_id, user_sub, author_name, rating, comment, created_at "
                        + "FROM interaction_ks.product_reviews WHERE product_id = ?"
        );
        selectReviewRatingsStmt = cqlSession.prepare(
                "SELECT rating FROM interaction_ks.product_reviews WHERE product_id = ?"
        );
    }

    @Override
    public void recordView(UUID productId) {
        cqlSession.execute(incrementViewStmt.bind(productId));
    }

    @Override
    public boolean toggleLike(UUID productId, String userSub) {
        Row existing = cqlSession.execute(selectLikeStmt.bind(productId, userSub)).one();
        if (existing != null) {
            cqlSession.execute(deleteLikeStmt.bind(productId, userSub));
            cqlSession.execute(decrementLikeStmt.bind(productId));
            return false;
        }
        cqlSession.execute(insertLikeStmt.bind(productId, userSub, Instant.now()));
        cqlSession.execute(incrementLikeStmt.bind(productId));
        return true;
    }

    @Override
    public ReviewResource addReview(UUID productId, String userSub, String authorName, int rating, String comment) {
        UUID reviewId = Uuids.timeBased();
        Instant now = Instant.now();
        cqlSession.execute(insertReviewStmt.bind(productId, reviewId, userSub, authorName, rating, comment, now));
        return new ReviewResource(reviewId, productId, userSub, authorName, rating, comment, now);
    }

    @Override
    public List<ReviewResource> getReviews(UUID productId) {
        ResultSet rs = cqlSession.execute(selectReviewsStmt.bind(productId));
        List<ReviewResource> list = new ArrayList<>();
        for (Row row : rs) {
            list.add(new ReviewResource(
                    row.getUuid("review_id"),
                    productId,
                    row.getString("user_sub"),
                    row.getString("author_name"),
                    row.getInt("rating"),
                    row.getString("comment"),
                    row.getInstant("created_at")
            ));
        }
        return list;
    }

    @Override
    public ProductStatsResource getStats(UUID productId, String nullableUserSub) {
        Row statsRow = cqlSession.execute(selectStatsStmt.bind(productId)).one();
        long viewsCount = statsRow != null ? statsRow.getLong("views_count") : 0L;
        long likesCount = statsRow != null ? Math.max(0L, statsRow.getLong("likes_count")) : 0L;

        boolean likedByMe = false;
        if (nullableUserSub != null) {
            likedByMe = cqlSession.execute(selectLikeStmt.bind(productId, nullableUserSub)).one() != null;
        }

        ResultSet ratingsRs = cqlSession.execute(selectReviewRatingsStmt.bind(productId));
        long reviewsCount = 0L;
        long ratingSum = 0L;
        for (Row row : ratingsRs) {
            reviewsCount++;
            ratingSum += row.getInt("rating");
        }
        double averageRating = reviewsCount > 0 ? (double) ratingSum / reviewsCount : 0.0;

        return new ProductStatsResource(productId, viewsCount, likesCount, averageRating, reviewsCount, likedByMe);
    }
}
