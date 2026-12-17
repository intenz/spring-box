package dev.springbox.catalog.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class InstancePortFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(InstancePortFilter.class);

    private final String serverPort;

    public InstancePortFilter(@Value("${server.port:8082}") String serverPort) {
        this.serverPort = serverPort;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        response.setHeader("X-Instance-Port", serverPort);
        if (request.getRequestURI().startsWith("/api/v1/catalog")
                || request.getRequestURI().startsWith("/api/v1/internal/stock")) {
            log.info("[instance-port={}] {} {}", serverPort, request.getMethod(), request.getRequestURI());
        }
        filterChain.doFilter(request, response);
    }
}
