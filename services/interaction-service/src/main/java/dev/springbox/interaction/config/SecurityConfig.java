package dev.springbox.interaction.config;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestClient;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter
    ) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/**", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/interactions/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/interactions/products/*/view").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/interactions/products/*/like").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/v1/interactions/products/*/reviews").authenticated()
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                )
                .build();
    }

    @Bean
    public Converter<Jwt, AbstractAuthenticationToken> jwtAuthenticationConverter(
            @Value("${AUTH_SERVICE_URL:http://localhost:8081}") String authServiceUrl
    ) {
        RestClient restClient = RestClient.builder().baseUrl(authServiceUrl).build();
        return jwt -> {
            List<String> groups = jwt.getClaimAsStringList("cognito:groups");
            String role = extractRoleFromGroups(groups);
            if (role == null) {
                role = fetchRoleFromAuthService(restClient, jwt.getTokenValue());
            }
            var authorities = List.of(new SimpleGrantedAuthority("ROLE_" + role));
            return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
        };
    }

    private String extractRoleFromGroups(List<String> groups) {
        if (groups == null || groups.isEmpty()) {
            return null;
        }
        if (groups.contains("ADMIN")) {
            return "ADMIN";
        }
        if (groups.contains("SELLER")) {
            return "SELLER";
        }
        if (groups.contains("BUYER")) {
            return "BUYER";
        }
        return null;
    }

    private String fetchRoleFromAuthService(RestClient restClient, String token) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> profile = restClient.get()
                    .uri("/api/v1/users/me")
                    .header("Authorization", "Bearer " + token)
                    .retrieve()
                    .body(Map.class);
            if (profile != null && profile.get("role") != null) {
                return profile.get("role").toString();
            }
        } catch (Exception ignored) {
            // Fallback to BUYER if auth-service is unreachable in isolated tests
        }
        return "BUYER";
    }

    /**
     * [LOCAL / TEST MODE ONLY]
     * Fallback HS256 decoder when the {@code cognito} profile is NOT active.
     */
    @Bean
    @Profile("!cognito")
    public JwtDecoder localFallbackJwtDecoder(
            @Value("${app.security.local-jwt-secret:springbox-local-dev-secret-key-min-32-bytes!}") String secret
    ) {
        SecretKeySpec key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        return NimbusJwtDecoder.withSecretKey(key).build();
    }
}
