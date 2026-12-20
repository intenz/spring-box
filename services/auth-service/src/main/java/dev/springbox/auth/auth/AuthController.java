package dev.springbox.auth.auth;

import dev.springbox.auth.auth.dto.AuthTokensResource;
import dev.springbox.auth.auth.dto.ConfirmEmailRequest;
import dev.springbox.auth.auth.dto.ForgotPasswordRequest;
import dev.springbox.auth.auth.dto.LoginRequest;
import dev.springbox.auth.auth.dto.RefreshTokenRequest;
import dev.springbox.auth.auth.dto.RegisterRequest;
import dev.springbox.auth.auth.dto.RegisterResponse;
import dev.springbox.auth.auth.dto.ResetPasswordRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthProvider authProvider;
    private final boolean cookieSecure;

    public AuthController(
            AuthProvider authProvider,
            @Value("${app.cookie.secure:false}") boolean cookieSecure
    ) {
        this.authProvider = authProvider;
        this.cookieSecure = cookieSecure;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        return authProvider.register(request);
    }

    @PostMapping("/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirm(@Valid @RequestBody ConfirmEmailRequest request) {
        authProvider.confirmEmail(request);
    }

    @PostMapping("/login")
    public AuthTokensResource login(@Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        AuthTokensResource tokens = authProvider.login(request);
        addAuthCookies(response, tokens);
        return tokens;
    }

    @PostMapping("/refresh")
    public AuthTokensResource refresh(
            @CookieValue(name = "springbox_refresh_token", required = false) String refreshTokenCookie,
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletResponse response
    ) {
        String refreshToken = (refreshTokenCookie != null && !refreshTokenCookie.isBlank())
                ? refreshTokenCookie
                : (request != null ? request.refreshToken() : null);
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Missing refresh token");
        }
        AuthTokensResource tokens = authProvider.refresh(refreshToken);
        addAuthCookies(response, tokens);
        return tokens;
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("springbox_access_token", "")
                .httpOnly(true).secure(cookieSecure).path("/").sameSite("Lax").maxAge(0).build().toString());
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("springbox_refresh_token", "")
                .httpOnly(true).secure(cookieSecure).path("/api/v1/auth").sameSite("Lax").maxAge(0).build().toString());
    }

    private void addAuthCookies(HttpServletResponse response, AuthTokensResource tokens) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("springbox_access_token", tokens.accessToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/")
                .sameSite("Lax")
                .maxAge(tokens.expiresInSeconds())
                .build().toString());
        if (tokens.refreshToken() != null) {
            response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from("springbox_refresh_token", tokens.refreshToken())
                    .httpOnly(true)
                    .secure(cookieSecure)
                    .path("/api/v1/auth")
                    .sameSite("Lax")
                    .maxAge(30L * 24 * 3600)
                    .build().toString());
        }
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authProvider.forgotPassword(request);
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authProvider.resetPassword(request);
    }
}
