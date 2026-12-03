package dev.springbox.auth.user;

import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller")
@PreAuthorize("hasAnyRole('SELLER', 'ADMIN')")
public class SellerDashboardController {

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(@AuthenticationPrincipal Jwt jwt) {
        return Map.of(
                "status", "ready",
                "sellerSub", jwt.getSubject(),
                "message", "Seller dashboard access granted"
        );
    }
}
