package dev.springbox.catalog;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void publicCatalogReturnsSeededSegmentsAndProductsWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/catalog/segments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/v1/catalog/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(greaterThanOrEqualTo(4)))
                .andExpect(jsonPath("$.items[0].media").isArray())
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void buyerCannotCreateProductsOrPresignMedia() throws Exception {
        mockMvc.perform(post("/api/v1/seller/media/presign")
                        .with(jwt().jwt(j -> j.subject("buyer-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileName": "photo.jpg",
                                  "contentType": "image/jpeg",
                                  "mediaType": "IMAGE"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void sellerCanCreateProductPresignAndAttachMultipleMediaButNotEditOthers() throws Exception {
        mockMvc.perform(post("/api/v1/seller/media/presign")
                        .with(jwt().jwt(j -> j.subject("seller-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fileName": "laptop.png",
                                  "contentType": "image/png",
                                  "mediaType": "IMAGE"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uploadUrl").isNotEmpty())
                .andExpect(jsonPath("$.s3Key").isNotEmpty());

        String response = mockMvc.perform(post("/api/v1/seller/products")
                        .with(jwt().jwt(j -> j.subject("seller-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "22222222-2222-2222-2222-222222222201",
                                  "title": "ASUS ROG Zephyrus G16",
                                  "description": "Gaming & creator laptop",
                                  "price": 75000.00,
                                  "stockQuantity": 4,
                                  "attributes": {"RAM": "32 GB", "GPU": "RTX 4070"}
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("ASUS ROG Zephyrus G16"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String productId = response.split("\"id\":\"")[1].split("\"")[0];

        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                        .with(jwt().jwt(j -> j.subject("seller-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "s3Key": "products/images/1.jpg",
                                  "url": "https://example.com/1.jpg",
                                  "mediaType": "IMAGE",
                                  "isMain": true,
                                  "sortOrder": 0
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isMain").value(true));

        // Another seller cannot modify this product
        mockMvc.perform(patch("/api/v1/seller/products/{id}", productId)
                        .with(jwt().jwt(j -> j.subject("other-seller"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hacked\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void filtersByPriceRangeInStockAndSearchQuery() throws Exception {
        // Create an out-of-stock product inside the price range to verify inStock=true filtering
        mockMvc.perform(post("/api/v1/seller/products")
                        .with(jwt().jwt(j -> j.subject("seller-filter"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "22222222-2222-2222-2222-222222222201",
                                  "title": "Out Of Stock Laptop",
                                  "description": "Currently unavailable",
                                  "price": 45000.00,
                                  "stockQuantity": 0,
                                  "attributes": {}
                                }
                                """))
                .andExpect(status().isCreated());

        String filteredJson = mockMvc.perform(get("/api/v1/catalog/products")
                        .param("minPrice", "40000")
                        .param("maxPrice", "60000")
                        .param("inStock", "true"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode items = objectMapper.readTree(filteredJson).get("items");
        assertTrue(items.size() >= 2);
        for (JsonNode item : items) {
            BigDecimal price = new BigDecimal(item.get("price").asText());
            assertTrue(price.compareTo(new BigDecimal("40000")) >= 0);
            assertTrue(price.compareTo(new BigDecimal("60000")) <= 0);
            assertTrue(item.get("stockQuantity").asInt() > 0);
        }

        mockMvc.perform(get("/api/v1/catalog/products")
                        .param("q", "MacBook"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].slug").value("macbook-pro-14-m4-pro"));
    }

    @Test
    void supportsSortingPriceAscPriceDescAndNewest() throws Exception {
        String ascJson = mockMvc.perform(get("/api/v1/catalog/products")
                        .param("sort", "price_asc")
                        .param("limit", "20"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode ascItems = objectMapper.readTree(ascJson).get("items");
        assertTrue(ascItems.size() >= 4);
        for (int i = 1; i < ascItems.size(); i++) {
            BigDecimal prev = new BigDecimal(ascItems.get(i - 1).get("price").asText());
            BigDecimal curr = new BigDecimal(ascItems.get(i).get("price").asText());
            assertTrue(prev.compareTo(curr) <= 0, "Expected ascending prices");
        }

        String descJson = mockMvc.perform(get("/api/v1/catalog/products")
                        .param("sort", "price_desc")
                        .param("limit", "20"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode descItems = objectMapper.readTree(descJson).get("items");
        assertTrue(descItems.size() >= 4);
        for (int i = 1; i < descItems.size(); i++) {
            BigDecimal prev = new BigDecimal(descItems.get(i - 1).get("price").asText());
            BigDecimal curr = new BigDecimal(descItems.get(i).get("price").asText());
            assertTrue(prev.compareTo(curr) >= 0, "Expected descending prices");
        }
    }

    @Test
    void supportsKeysetCursorPaginationWithoutDuplicatesOrSkips() throws Exception {
        // Fetch all products via limit=2 cursor pagination (price_asc)
        List<String> pagedIds = new ArrayList<>();
        String cursor = null;
        int pages = 0;

        do {
            var request = get("/api/v1/catalog/products")
                    .param("sort", "price_asc")
                    .param("limit", "2");
            if (cursor != null) {
                request = request.param("cursor", cursor);
            }
            String body = mockMvc.perform(request)
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();

            JsonNode root = objectMapper.readTree(body);
            JsonNode items = root.get("items");
            assertTrue(items.size() <= 2);
            for (JsonNode item : items) {
                pagedIds.add(item.get("id").asText());
            }

            boolean hasNext = root.get("hasNext").asBoolean();
            cursor = root.get("nextCursor").isNull() ? null : root.get("nextCursor").asText();
            if (hasNext) {
                assertNotNull(cursor);
                assertEquals(2, items.size());
            } else {
                assertNull(cursor);
            }
            pages++;
        } while (cursor != null && pages < 10);

        assertFalse(pagedIds.isEmpty());
        Set<String> uniqueIds = new HashSet<>(pagedIds);
        assertEquals(pagedIds.size(), uniqueIds.size(), "Cursor pagination must not return duplicates");

        // Also verify newest cursor pagination
        String newestPage1 = mockMvc.perform(get("/api/v1/catalog/products")
                        .param("sort", "newest")
                        .param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode p1 = objectMapper.readTree(newestPage1);
        String p1Cursor = p1.get("nextCursor").asText();
        Set<String> p1Ids = Set.of(
                p1.get("items").get(0).get("id").asText(),
                p1.get("items").get(1).get("id").asText()
        );

        String newestPage2 = mockMvc.perform(get("/api/v1/catalog/products")
                        .param("sort", "newest")
                        .param("limit", "2")
                        .param("cursor", p1Cursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode p2 = objectMapper.readTree(newestPage2);
        for (JsonNode item : p2.get("items")) {
            assertFalse(p1Ids.contains(item.get("id").asText()));
        }

        // Invalid cursor returns 400
        mockMvc.perform(get("/api/v1/catalog/products")
                        .param("cursor", "!!!not-base64!!!"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void sellerCanSuggestCategoryAndAdminCanListApproveAndDelete() throws Exception {
        // Seller cannot access admin category endpoints
        mockMvc.perform(get("/api/v1/admin/categories")
                        .with(jwt().jwt(j -> j.subject("seller-cat"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER"))))
                .andExpect(status().isForbidden());

        // Seller suggests a new category -> 201 PENDING
        String suggestJson = mockMvc.perform(post("/api/v1/seller/categories/suggest")
                        .with(jwt().jwt(j -> j.subject("seller-cat"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "segmentId": "11111111-1111-1111-1111-111111111101",
                                  "name": "Ігрові консолі"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.createdBySub").value("seller-cat"))
                .andExpect(jsonPath("$.slug").value("ihrovi-konsoli"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String suggestedId = objectMapper.readTree(suggestJson).get("id").asText();

        // Duplicate suggestion -> 409 Conflict
        mockMvc.perform(post("/api/v1/seller/categories/suggest")
                        .with(jwt().jwt(j -> j.subject("seller-cat"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "segmentId": "11111111-1111-1111-1111-111111111101",
                                  "name": "Ігрові консолі"
                                }
                                """))
                .andExpect(status().isConflict());

        // PENDING category must NOT appear in public /api/v1/catalog/segments
        String publicSegmentsBefore = mockMvc.perform(get("/api/v1/catalog/segments"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(publicSegmentsBefore.contains(suggestedId));

        // Admin lists categories and sees the PENDING category
        String adminList = mockMvc.perform(get("/api/v1/admin/categories")
                        .with(jwt().jwt(j -> j.subject("admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(adminList.contains(suggestedId));

        // Admin approves PENDING -> ACTIVE
        mockMvc.perform(patch("/api/v1/admin/categories/{id}", suggestedId)
                        .with(jwt().jwt(j -> j.subject("admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "ACTIVE",
                                  "sortOrder": 10
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.sortOrder").value(10));

        // Approved empty category is hidden from buyer segments by default, but visible with includeEmpty=true
        String buyerSegmentsAfter = mockMvc.perform(get("/api/v1/catalog/segments"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(buyerSegmentsAfter.contains(suggestedId));

        String sellerSegmentsAfter = mockMvc.perform(get("/api/v1/catalog/segments")
                        .param("includeEmpty", "true"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertTrue(sellerSegmentsAfter.contains(suggestedId));

        // Deleting a category that has products -> 409 Conflict
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", "22222222-2222-2222-2222-222222222201")
                        .with(jwt().jwt(j -> j.subject("admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isConflict());

        // Admin deletes unused category -> 204 No Content
        mockMvc.perform(delete("/api/v1/admin/categories/{id}", suggestedId)
                        .with(jwt().jwt(j -> j.subject("admin-1"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNoContent());

        // Deleted category no longer in public segments
        String publicSegmentsDeleted = mockMvc.perform(get("/api/v1/catalog/segments"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertFalse(publicSegmentsDeleted.contains(suggestedId));
    }

    @Test
    void internalStockReserveAndReleaseAreAtomicAndAuthenticated() throws Exception {
        // Unauthenticated requests are rejected
        mockMvc.perform(post("/api/v1/internal/stock/reserve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    { "productId": "33333333-3333-3333-3333-333333333301", "quantity": 1 }
                                  ]
                                }
                                """))
                .andExpect(status().isUnauthorized());

        // Create two test products
        String productAJson = mockMvc.perform(post("/api/v1/seller/products")
                        .with(jwt().jwt(j -> j.subject("seller-stock"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "22222222-2222-2222-2222-222222222201",
                                  "title": "Stock Test Product A",
                                  "description": "Item A",
                                  "price": 1000.00,
                                  "stockQuantity": 10,
                                  "attributes": {}
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String productAId = objectMapper.readTree(productAJson).get("id").asText();

        String productBJson = mockMvc.perform(post("/api/v1/seller/products")
                        .with(jwt().jwt(j -> j.subject("seller-stock"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": "22222222-2222-2222-2222-222222222201",
                                  "title": "Stock Test Product B",
                                  "description": "Item B",
                                  "price": 2000.00,
                                  "stockQuantity": 2,
                                  "attributes": {}
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String productBId = objectMapper.readTree(productBJson).get("id").asText();

        // Warm cache for product A before reserve
        mockMvc.perform(get("/api/v1/catalog/products/{id}", productAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(10));

        // 1. Reserve decrements stock (204)
        mockMvc.perform(post("/api/v1/internal/stock/reserve")
                        .with(jwt().jwt(j -> j.subject("buyer-stock"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    { "productId": "%s", "quantity": 3 },
                                    { "productId": "%s", "quantity": 1 }
                                  ]
                                }
                                """.formatted(productAId, productBId)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/catalog/products/{id}", productAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(7));
        mockMvc.perform(get("/api/v1/catalog/products/{id}", productBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(1));

        // 2. Reserve exceeding available stock on second item -> 409 Conflict and rolls back first item
        mockMvc.perform(post("/api/v1/internal/stock/reserve")
                        .with(jwt().jwt(j -> j.subject("buyer-stock"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    { "productId": "%s", "quantity": 2 },
                                    { "productId": "%s", "quantity": 5 }
                                  ]
                                }
                                """.formatted(productAId, productBId)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/catalog/products/{id}", productAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(7));
        mockMvc.perform(get("/api/v1/catalog/products/{id}", productBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(1));

        // 3. Release restores stock (204)
        mockMvc.perform(post("/api/v1/internal/stock/release")
                        .with(jwt().jwt(j -> j.subject("buyer-stock"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "items": [
                                    { "productId": "%s", "quantity": 3 },
                                    { "productId": "%s", "quantity": 1 }
                                  ]
                                }
                                """.formatted(productAId, productBId)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/catalog/products/{id}", productAId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(10));
        mockMvc.perform(get("/api/v1/catalog/products/{id}", productBId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(2));
    }
}
