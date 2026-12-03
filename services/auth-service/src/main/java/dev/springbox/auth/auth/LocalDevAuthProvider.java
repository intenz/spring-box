package dev.springbox.auth.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import dev.springbox.auth.auth.dto.AuthTokensResource;
import dev.springbox.auth.auth.dto.ConfirmEmailRequest;
import dev.springbox.auth.auth.dto.ForgotPasswordRequest;
import dev.springbox.auth.auth.dto.LoginRequest;
import dev.springbox.auth.auth.dto.RegisterRequest;
import dev.springbox.auth.auth.dto.RegisterResponse;
import dev.springbox.auth.auth.dto.ResetPasswordRequest;
import dev.springbox.auth.user.Role;
import dev.springbox.auth.user.UserEntity;
import dev.springbox.auth.user.UserRepository;
import dev.springbox.auth.user.UserStatus;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * [LOCAL / TEST MODE ONLY]
 * Активний за замовчуванням (коли {@code app.aws.cognito.enabled=false}).
 * Зберігає користувачів у локальній PostgreSQL ({@code auth_db}) та підписує JWT локально (HS256)
 * без викликів до AWS Cognito — зручно для офлайн-розробки та автотестів.
 * Для продакшну / реального AWS перемикайтеся на профіль {@code cognito} ({@link CognitoAuthProvider}).
 */
@Service
@ConditionalOnProperty(name = "app.aws.cognito.enabled", havingValue = "false", matchIfMissing = true)
public class LocalDevAuthProvider implements AuthProvider {

    private static final long TOKEN_TTL_SECONDS = 3600L;

    private final UserRepository userRepository;
    private final byte[] jwtSecretBytes;
    private final Map<String, String> localPasswords = new ConcurrentHashMap<>();
    private final Map<String, String> localResetCodes = new ConcurrentHashMap<>();

    public LocalDevAuthProvider(
            UserRepository userRepository,
            @Value("${app.security.local-jwt-secret:springbox-local-dev-secret-key-min-32-bytes!}") String secret
    ) {
        this.userRepository = userRepository;
        this.jwtSecretBytes = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Self-registration as ADMIN is not allowed");
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already registered");
        }
        String sub = "local-" + UUID.randomUUID();
        UserEntity user = new UserEntity(
                UUID.randomUUID(),
                sub,
                request.email(),
                request.fullName(),
                request.role(),
                UserStatus.ACTIVE
        );
        userRepository.save(user);
        localPasswords.put(request.email(), request.password());

        return new RegisterResponse(
                request.email(),
                request.role(),
                false,
                "Registered in local dev mode (no email confirmation needed)."
        );
    }

    @Override
    public void confirmEmail(ConfirmEmailRequest request) {
        // Local dev mode auto-confirms users on registration.
    }

    @Override
    @Transactional(readOnly = true)
    public AuthTokensResource login(LoginRequest request) {
        UserEntity user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        String expectedPassword = localPasswords.get(request.email());
        if (expectedPassword == null || !expectedPassword.equals(request.password())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        String token = signJwt(user);
        return new AuthTokensResource(token, token, "local-refresh-" + user.getCognitoSub(), TOKEN_TTL_SECONDS);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthTokensResource refresh(String refreshToken) {
        String sub = refreshToken.replace("local-refresh-", "");
        UserEntity user = userRepository.findByCognitoSub(sub)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        String token = signJwt(user);
        return new AuthTokensResource(token, token, refreshToken, TOKEN_TTL_SECONDS);
    }

    @Override
    @Transactional(readOnly = true)
    public void forgotPassword(ForgotPasswordRequest request) {
        userRepository.findByEmail(request.email())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        localResetCodes.put(request.email(), "000000");
    }

    @Override
    public void resetPassword(ResetPasswordRequest request) {
        String expectedCode = localResetCodes.get(request.email());
        if (expectedCode == null || !expectedCode.equals(request.code())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reset code");
        }
        localPasswords.put(request.email(), request.newPassword());
        localResetCodes.remove(request.email());
    }

    private String signJwt(UserEntity user) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getCognitoSub())
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .claim("cognito:groups", List.of(user.getRole().name()))
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(TOKEN_TTL_SECONDS)))
                .build();
        SignedJWT signedJWT = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        try {
            signedJWT.sign(new MACSigner(jwtSecretBytes));
            return signedJWT.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException("Failed to sign local JWT", e);
        }
    }
}
