package dev.springbox.gateway.config;

import java.net.InetSocketAddress;
import java.util.Optional;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

@Configuration
public class RateLimiterConfig {

    /**
     * Resolves the client IP address for Redis Token Bucket rate limiting.
     * Prefers the first IP in the {@code X-Forwarded-For} header when present,
     * falling back to the remote socket address.
     */
    @Bean
    @Primary
    public KeyResolver ipKeyResolver() {
        return exchange -> {
            String forwardedFor = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                String clientIp = forwardedFor.split(",")[0].trim();
                if (!clientIp.isEmpty()) {
                    return Mono.just(clientIp);
                }
            }
            String remoteIp = Optional.ofNullable(exchange.getRequest().getRemoteAddress())
                    .map(InetSocketAddress::getAddress)
                    .map(addr -> addr.getHostAddress())
                    .orElse("unknown");
            return Mono.just(remoteIp);
        };
    }
}
