package dev.springbox.auth.auth;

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
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AuthFlowType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.CognitoIdentityProviderException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ConfirmForgotPasswordRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ConfirmSignUpRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.InitiateAuthRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.SignUpRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.SignUpResponse;

/**
 * [AWS COGNITO MODE]
 * Активний при {@code SPRING_PROFILES_ACTIVE=cognito} ({@code app.aws.cognito.enabled=true}).
 * Делегує реєстрацію, email-підтвердження та логін реальному сервісу AWS Cognito,
 * а в локальній PostgreSQL ({@code auth_db}) синхронізує бізнес-профіль користувача.
 */
@Service
@ConditionalOnProperty(name = "app.aws.cognito.enabled", havingValue = "true")
public class CognitoAuthProvider implements AuthProvider {

    private final CognitoIdentityProviderClient cognitoClient;
    private final UserRepository userRepository;
    private final String clientId;
    private final String clientSecret;

    public CognitoAuthProvider(
            UserRepository userRepository,
            @Value("${app.aws.region:eu-north-1}") String region,
            @Value("${app.aws.cognito.client-id}") String clientId,
            @Value("${app.aws.cognito.client-secret:}") String clientSecret
    ) {
        this.userRepository = userRepository;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.cognitoClient = CognitoIdentityProviderClient.builder()
                .region(Region.of(region))
                .credentialsProvider(AnonymousCredentialsProvider.create())
                .build();
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Self-registration as ADMIN is not allowed");
        }
        SignUpResponse signUpResponse;
        try {
            var signUpBuilder = SignUpRequest.builder()
                    .clientId(clientId)
                    .username(request.email())
                    .password(request.password())
                    .userAttributes(List.of(
                            AttributeType.builder().name("email").value(request.email()).build(),
                            AttributeType.builder().name("name").value(request.fullName()).build()
                    ));
            String secretHash = computeSecretHash(request.email());
            if (secretHash != null) {
                signUpBuilder.secretHash(secretHash);
            }
            signUpResponse = cognitoClient.signUp(signUpBuilder.build());
        } catch (CognitoIdentityProviderException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.awsErrorDetails().errorMessage(), ex);
        }

        userRepository.findByEmail(request.email()).orElseGet(() ->
                userRepository.save(new UserEntity(
                        UUID.randomUUID(),
                        signUpResponse.userSub(),
                        request.email(),
                        request.fullName(),
                        request.role(),
                        UserStatus.ACTIVE
                ))
        );

        return new RegisterResponse(
                request.email(),
                request.role(),
                !Boolean.TRUE.equals(signUpResponse.userConfirmed()),
                "Registration successful. Check your email for the confirmation code."
        );
    }

    @Override
    public void confirmEmail(ConfirmEmailRequest request) {
        try {
            var confirmBuilder = ConfirmSignUpRequest.builder()
                    .clientId(clientId)
                    .username(request.email())
                    .confirmationCode(request.code());
            String secretHash = computeSecretHash(request.email());
            if (secretHash != null) {
                confirmBuilder.secretHash(secretHash);
            }
            cognitoClient.confirmSignUp(confirmBuilder.build());
        } catch (CognitoIdentityProviderException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.awsErrorDetails().errorMessage(), ex);
        }
    }

    @Override
    public AuthTokensResource login(LoginRequest request) {
        try {
            Map<String, String> params = new HashMap<>();
            params.put("USERNAME", request.email());
            params.put("PASSWORD", request.password());
            String secretHash = computeSecretHash(request.email());
            if (secretHash != null) {
                params.put("SECRET_HASH", secretHash);
            }

            var response = cognitoClient.initiateAuth(InitiateAuthRequest.builder()
                    .authFlow(AuthFlowType.USER_PASSWORD_AUTH)
                    .clientId(clientId)
                    .authParameters(params)
                    .build());

            var result = response.authenticationResult();
            return new AuthTokensResource(
                    result.accessToken(),
                    result.idToken(),
                    result.refreshToken(),
                    result.expiresIn()
            );
        } catch (CognitoIdentityProviderException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, ex.awsErrorDetails().errorMessage(), ex);
        }
    }

    @Override
    public AuthTokensResource refresh(String refreshToken) {
        try {
            var response = cognitoClient.initiateAuth(InitiateAuthRequest.builder()
                    .authFlow(AuthFlowType.REFRESH_TOKEN_AUTH)
                    .clientId(clientId)
                    .authParameters(Map.of("REFRESH_TOKEN", refreshToken))
                    .build());

            var result = response.authenticationResult();
            return new AuthTokensResource(
                    result.accessToken(),
                    result.idToken(),
                    refreshToken,
                    result.expiresIn()
            );
        } catch (CognitoIdentityProviderException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, ex.awsErrorDetails().errorMessage(), ex);
        }
    }

    @Override
    public void forgotPassword(ForgotPasswordRequest request) {
        try {
            var builder = software.amazon.awssdk.services.cognitoidentityprovider.model.ForgotPasswordRequest.builder()
                    .clientId(clientId)
                    .username(request.email());
            String secretHash = computeSecretHash(request.email());
            if (secretHash != null) {
                builder.secretHash(secretHash);
            }
            cognitoClient.forgotPassword(builder.build());
        } catch (CognitoIdentityProviderException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.awsErrorDetails().errorMessage(), ex);
        }
    }

    @Override
    public void resetPassword(ResetPasswordRequest request) {
        try {
            var builder = ConfirmForgotPasswordRequest.builder()
                    .clientId(clientId)
                    .username(request.email())
                    .confirmationCode(request.code())
                    .password(request.newPassword());
            String secretHash = computeSecretHash(request.email());
            if (secretHash != null) {
                builder.secretHash(secretHash);
            }
            cognitoClient.confirmForgotPassword(builder.build());
        } catch (CognitoIdentityProviderException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.awsErrorDetails().errorMessage(), ex);
        }
    }

    private String computeSecretHash(String username) {
        if (clientSecret == null || clientSecret.isBlank()) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clientSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(username.getBytes(StandardCharsets.UTF_8));
            byte[] rawHmac = mac.doFinal(clientId.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(rawHmac);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute Cognito SECRET_HASH", ex);
        }
    }
}
