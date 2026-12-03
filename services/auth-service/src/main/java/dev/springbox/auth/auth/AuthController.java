package dev.springbox.auth.auth;

import dev.springbox.auth.auth.dto.AuthTokensResource;
import dev.springbox.auth.auth.dto.ConfirmEmailRequest;
import dev.springbox.auth.auth.dto.ForgotPasswordRequest;
import dev.springbox.auth.auth.dto.LoginRequest;
import dev.springbox.auth.auth.dto.RefreshTokenRequest;
import dev.springbox.auth.auth.dto.RegisterRequest;
import dev.springbox.auth.auth.dto.RegisterResponse;
import dev.springbox.auth.auth.dto.ResetPasswordRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthProvider authProvider;

    public AuthController(AuthProvider authProvider) {
        this.authProvider = authProvider;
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
    public AuthTokensResource login(@Valid @RequestBody LoginRequest request) {
        return authProvider.login(request);
    }

    @PostMapping("/refresh")
    public AuthTokensResource refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authProvider.refresh(request.refreshToken());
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
