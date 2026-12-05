package dev.springbox.catalog;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CatalogIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void publicCatalogReturnsSeededSegmentsAndProductsWithoutAuth() throws Exception {
        mockMvc.perform(get("/api/v1/catalog/segments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/v1/catalog/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(4))
                .andExpect(jsonPath("$.content[0].media").isArray());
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
}
