package dev.springbox.auth.auth;

import dev.springbox.auth.auth.dto.AuthTokensResource;
import dev.springbox.auth.auth.dto.ConfirmEmailRequest;
import dev.springbox.auth.auth.dto.ForgotPasswordRequest;
import dev.springbox.auth.auth.dto.LoginRequest;
import dev.springbox.auth.auth.dto.RegisterRequest;
import dev.springbox.auth.auth.dto.RegisterResponse;
import dev.springbox.auth.auth.dto.ResetPasswordRequest;

public interface AuthProvider {

    RegisterResponse register(RegisterRequest request);

    void confirmEmail(ConfirmEmailRequest request);

    AuthTokensResource login(LoginRequest request);

    AuthTokensResource refresh(String refreshToken);

    void forgotPassword(ForgotPasswordRequest request);

    void resetPassword(ResetPasswordRequest request);
}
