package dev.springbox.catalog.product;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
public class ProductRepositoryImpl implements ProductRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    private final DataSource dataSource;
    private volatile Boolean isPostgres;

    public ProductRepositoryImpl(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public ProductSlice searchPublicProducts(
            String query,
            UUID categoryId,
            UUID segmentId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            String sort,
            String cursor,
            int limit
    ) {
        int effectiveLimit = Math.clamp(limit, 1, 50);
        String normalizedQuery = (query == null || query.isBlank()) ? null : query.trim();
        String effectiveSort = normalizeSort(sort, normalizedQuery != null);

        List<ProductEntity> fetched = isPostgreSql()
                ? executePostgresQuery(normalizedQuery, categoryId, segmentId, minPrice, maxPrice, inStock, effectiveSort, cursor, effectiveLimit)
                : executeJpqlFallbackQuery(normalizedQuery, categoryId, segmentId, minPrice, maxPrice, inStock, effectiveSort, cursor, effectiveLimit);

        boolean hasNext = fetched.size() > effectiveLimit;
        List<ProductEntity> items = hasNext ? fetched.subList(0, effectiveLimit) : fetched;
        String nextCursor = hasNext ? encodeNextCursor(effectiveSort, cursor, items) : null;
        return new ProductSlice(items, nextCursor, hasNext);
    }

    @SuppressWarnings("unchecked")
    private List<ProductEntity> executePostgresQuery(
            String q,
            UUID categoryId,
            UUID segmentId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            String sort,
            String cursor,
            int limit
    ) {
        StringBuilder sql = new StringBuilder("SELECT p.* FROM products p WHERE p.status = 'ACTIVE'");
        Map<String, Object> params = new HashMap<>();

        if (categoryId != null) {
            sql.append(" AND p.category_id = :categoryId");
            params.put("categoryId", categoryId);
        }
        if (segmentId != null) {
            sql.append(" AND p.category_id IN (SELECT c.id FROM categories c WHERE c.segment_id = :segmentId)");
            params.put("segmentId", segmentId);
        }
        if (minPrice != null) {
            sql.append(" AND p.price >= :minPrice");
            params.put("minPrice", minPrice);
        }
        if (maxPrice != null) {
            sql.append(" AND p.price <= :maxPrice");
            params.put("maxPrice", maxPrice);
        }
        if (Boolean.TRUE.equals(inStock)) {
            sql.append(" AND p.stock_quantity > 0");
        }
        if (q != null) {
            sql.append(" AND (p.search_vector @@ websearch_to_tsquery('simple', :q) OR word_similarity(:q, p.title) > 0.35)");
            params.put("q", q);
        }

        int offset = 0;
        if (cursor != null && !cursor.isBlank()) {
            String decoded = decodeCursor(cursor);
            switch (sort) {
                case "price_asc" -> {
                    PriceCursor pc = parsePriceCursor(decoded);
                    sql.append(" AND (p.price > :cursorPrice OR (p.price = :cursorPrice AND p.id > :cursorId))");
                    params.put("cursorPrice", pc.price());
                    params.put("cursorId", pc.id());
                }
                case "price_desc" -> {
                    PriceCursor pc = parsePriceCursor(decoded);
                    sql.append(" AND (p.price < :cursorPrice OR (p.price = :cursorPrice AND p.id < :cursorId))");
                    params.put("cursorPrice", pc.price());
                    params.put("cursorId", pc.id());
                }
                case "relevance" -> offset = parseOffsetCursor(decoded);
                default -> {
                    NewestCursor nc = parseNewestCursor(decoded);
                    sql.append(" AND (p.created_at < :cursorCreatedAt OR (p.created_at = :cursorCreatedAt AND p.id < :cursorId))");
                    params.put("cursorCreatedAt", Timestamp.from(nc.createdAt()));
                    params.put("cursorId", nc.id());
                }
            }
        }

        switch (sort) {
            case "price_asc" -> sql.append(" ORDER BY p.price ASC, p.id ASC");
            case "price_desc" -> sql.append(" ORDER BY p.price DESC, p.id DESC");
            case "relevance" -> sql.append(
                    " ORDER BY (ts_rank(p.search_vector, websearch_to_tsquery('simple', :q)) + word_similarity(:q, p.title)) DESC, p.created_at DESC, p.id DESC"
            );
            default -> sql.append(" ORDER BY p.created_at DESC, p.id DESC");
        }

        sql.append(" LIMIT :limitPlusOne");
        params.put("limitPlusOne", limit + 1);
        if (offset > 0) {
            sql.append(" OFFSET :offsetVal");
            params.put("offsetVal", offset);
        }

        Query nativeQuery = entityManager.createNativeQuery(sql.toString(), ProductEntity.class);
        params.forEach(nativeQuery::setParameter);
        return nativeQuery.getResultList();
    }

    private List<ProductEntity> executeJpqlFallbackQuery(
            String q,
            UUID categoryId,
            UUID segmentId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            Boolean inStock,
            String sort,
            String cursor,
            int limit
    ) {
        StringBuilder jpql = new StringBuilder("SELECT p FROM ProductEntity p WHERE p.status = :activeStatus");
        Map<String, Object> params = new HashMap<>();
        params.put("activeStatus", ProductStatus.ACTIVE);

        if (categoryId != null) {
            jpql.append(" AND p.categoryId = :categoryId");
            params.put("categoryId", categoryId);
        }
        if (segmentId != null) {
            jpql.append(" AND p.categoryId IN (SELECT c.id FROM CategoryEntity c WHERE c.segmentId = :segmentId)");
            params.put("segmentId", segmentId);
        }
        if (minPrice != null) {
            jpql.append(" AND p.price >= :minPrice");
            params.put("minPrice", minPrice);
        }
        if (maxPrice != null) {
            jpql.append(" AND p.price <= :maxPrice");
            params.put("maxPrice", maxPrice);
        }
        if (Boolean.TRUE.equals(inStock)) {
            jpql.append(" AND p.stockQuantity > 0");
        }
        if (q != null) {
            jpql.append(" AND (LOWER(p.title) LIKE LOWER(CONCAT('%', :q, '%')) OR LOWER(COALESCE(p.description, '')) LIKE LOWER(CONCAT('%', :q, '%')))");
            params.put("q", q);
        }

        int offset = 0;
        if (cursor != null && !cursor.isBlank()) {
            String decoded = decodeCursor(cursor);
            switch (sort) {
                case "price_asc" -> {
                    PriceCursor pc = parsePriceCursor(decoded);
                    jpql.append(" AND (p.price > :cursorPrice OR (p.price = :cursorPrice AND p.id > :cursorId))");
                    params.put("cursorPrice", pc.price());
                    params.put("cursorId", pc.id());
                }
                case "price_desc" -> {
                    PriceCursor pc = parsePriceCursor(decoded);
                    jpql.append(" AND (p.price < :cursorPrice OR (p.price = :cursorPrice AND p.id < :cursorId))");
                    params.put("cursorPrice", pc.price());
                    params.put("cursorId", pc.id());
                }
                case "relevance" -> offset = parseOffsetCursor(decoded);
                default -> {
                    NewestCursor nc = parseNewestCursor(decoded);
                    jpql.append(" AND (p.createdAt < :cursorCreatedAt OR (p.createdAt = :cursorCreatedAt AND p.id < :cursorId))");
                    params.put("cursorCreatedAt", nc.createdAt());
                    params.put("cursorId", nc.id());
                }
            }
        }

        switch (sort) {
            case "price_asc" -> jpql.append(" ORDER BY p.price ASC, p.id ASC");
            case "price_desc" -> jpql.append(" ORDER BY p.price DESC, p.id DESC");
            default -> jpql.append(" ORDER BY p.createdAt DESC, p.id DESC");
        }

        TypedQuery<ProductEntity> typedQuery = entityManager.createQuery(jpql.toString(), ProductEntity.class);
        params.forEach(typedQuery::setParameter);
        if (offset > 0) {
            typedQuery.setFirstResult(offset);
        }
        typedQuery.setMaxResults(limit + 1);
        return typedQuery.getResultList();
    }

    private String normalizeSort(String sort, boolean hasQuery) {
        if (sort == null || sort.isBlank()) {
            return "newest";
        }
        return switch (sort.trim().toLowerCase()) {
            case "price_asc" -> "price_asc";
            case "price_desc" -> "price_desc";
            case "relevance" -> hasQuery ? "relevance" : "newest";
            default -> "newest";
        };
    }

    private String encodeNextCursor(String sort, String currentCursor, List<ProductEntity> items) {
        if (items.isEmpty()) {
            return null;
        }
        String raw;
        if ("relevance".equals(sort)) {
            int currentOffset = (currentCursor == null || currentCursor.isBlank())
                    ? 0
                    : parseOffsetCursor(decodeCursor(currentCursor));
            raw = "offset|" + (currentOffset + items.size());
        } else {
            ProductEntity last = items.get(items.size() - 1);
            if ("price_asc".equals(sort) || "price_desc".equals(sort)) {
                raw = last.getPrice().toPlainString() + "|" + last.getId();
            } else {
                raw = last.getCreatedAt().toString() + "|" + last.getId();
            }
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private String decodeCursor(String cursor) {
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(cursor);
            return new String(decoded, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
    }

    private NewestCursor parseNewestCursor(String decoded) {
        String[] parts = decoded.split("\\|", 2);
        if (parts.length != 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
        try {
            return new NewestCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
    }

    private PriceCursor parsePriceCursor(String decoded) {
        String[] parts = decoded.split("\\|", 2);
        if (parts.length != 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
        try {
            return new PriceCursor(new BigDecimal(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
    }

    private int parseOffsetCursor(String decoded) {
        String[] parts = decoded.split("\\|", 2);
        if (parts.length != 2 || !"offset".equals(parts[0])) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
        try {
            int offset = Integer.parseInt(parts[1]);
            if (offset < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
            }
            return offset;
        } catch (NumberFormatException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid cursor");
        }
    }

    private boolean isPostgreSql() {
        Boolean cached = isPostgres;
        if (cached != null) {
            return cached;
        }
        try (Connection connection = dataSource.getConnection()) {
            String productName = connection.getMetaData().getDatabaseProductName();
            boolean pg = productName != null && productName.toLowerCase().contains("postgresql");
            isPostgres = pg;
            return pg;
        } catch (SQLException e) {
            isPostgres = false;
            return false;
        }
    }

    private record NewestCursor(Instant createdAt, UUID id) {
    }

    private record PriceCursor(BigDecimal price, UUID id) {
    }
}
