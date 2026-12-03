package dev.springbox.auth;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.springbox.auth.user.Role;
import dev.springbox.auth.user.UserEntity;
import dev.springbox.auth.user.UserRepository;
import dev.springbox.auth.user.UserStatus;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AuthRbacIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @BeforeEach
    void cleanDb() {
        userRepository.deleteAll();
    }

    @Test
    void unauthenticatedRequestToMeReturns401() throws Exception {
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void firstAuthenticatedRequestProvisionsUserInPostgres() throws Exception {
        mockMvc.perform(get("/api/v1/users/me")
                        .with(jwt().jwt(builder -> builder
                                .subject("cognito-sub-1")
                                .claim("email", "buyer@springbox.dev")
                                .claim("name", "Ivan Buyer")
                                .claim("cognito:groups", List.of("BUYER")))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("buyer@springbox.dev"))
                .andExpect(jsonPath("$.role").value("BUYER"));
    }

    @Test
    void rbacEnforcesBuyerSellerAndAdminPermissions() throws Exception {
        UserEntity buyer = userRepository.save(new UserEntity(
                UUID.randomUUID(), "sub-buyer", "b@springbox.dev", "Buyer", Role.BUYER, UserStatus.ACTIVE));
        userRepository.save(new UserEntity(
                UUID.randomUUID(), "sub-seller", "s@springbox.dev", "Seller", Role.SELLER, UserStatus.ACTIVE));
        userRepository.save(new UserEntity(
                UUID.randomUUID(), "sub-admin", "a@springbox.dev", "Admin", Role.ADMIN, UserStatus.ACTIVE));

        // BUYER cannot access seller or admin endpoints
        mockMvc.perform(get("/api/v1/seller/dashboard")
                        .with(jwt().jwt(j -> j.subject("sub-buyer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/users")
                        .with(jwt().jwt(j -> j.subject("sub-buyer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_BUYER"))))
                .andExpect(status().isForbidden());

        // SELLER can access seller dashboard, but not admin
        mockMvc.perform(get("/api/v1/seller/dashboard")
                        .with(jwt().jwt(j -> j.subject("sub-seller"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ready"));
        mockMvc.perform(get("/api/v1/admin/users")
                        .with(jwt().jwt(j -> j.subject("sub-seller"))
                                .authorities(new SimpleGrantedAuthority("ROLE_SELLER"))))
                .andExpect(status().isForbidden());

        // ADMIN can list users and promote BUYER to SELLER
        mockMvc.perform(get("/api/v1/admin/users")
                        .with(jwt().jwt(j -> j.subject("sub-admin"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3));

        mockMvc.perform(patch("/api/v1/admin/users/{id}/role", buyer.getId())
                        .with(jwt().jwt(j -> j.subject("sub-admin"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"SELLER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("SELLER"));
    }

    @Test
    void localRegisterAndLoginFlowIssuesValidJwt() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "new.seller@springbox.dev",
                                  "password": "Password123!",
                                  "fullName": "Olena Seller",
                                  "role": "SELLER"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("SELLER"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "new.seller@springbox.dev",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mockMvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "new.seller@springbox.dev"
                                }
                                """))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "new.seller@springbox.dev",
                                  "code": "000000",
                                  "newPassword": "NewPassword123!"
                                }
                                """))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "new.seller@springbox.dev",
                                  "password": "NewPassword123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }
}
