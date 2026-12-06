package dev.springbox.gateway;

import dev.springbox.gateway.config.RateLimiterConfig;
import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterConfigTest {

    private final KeyResolver keyResolver = new RateLimiterConfig().ipKeyResolver();

    @Test
    void resolvesFirstIpFromXForwardedForHeader() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/catalog/products")
                .header("X-Forwarded-For", "203.0.113.10, 10.0.0.1")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 12345))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        String key = keyResolver.resolve(exchange).block();
        assertThat(key).isEqualTo("203.0.113.10");
    }

    @Test
    void fallsBackToRemoteAddressWhenXForwardedForIsMissing() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/catalog/products")
                .remoteAddress(new InetSocketAddress("192.168.1.42", 54321))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        String key = keyResolver.resolve(exchange).block();
        assertThat(key).isEqualTo("192.168.1.42");
    }

    @Test
    void fallsBackToUnknownWhenNoIpIsAvailable() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/catalog/products")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        String key = keyResolver.resolve(exchange).block();
        assertThat(key).isEqualTo("unknown");
    }
}
