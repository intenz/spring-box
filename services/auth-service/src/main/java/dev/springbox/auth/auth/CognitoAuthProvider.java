package dev.springbox.auth.auth;

import dev.springbox.auth.auth.dto.AuthTokensResource;
import dev.springbox.auth.auth.dto.ConfirmEmailRequest;
import dev.springbox.auth.auth.dto.LoginRequest;
import dev.springbox.auth.auth.dto.RegisterRequest;
import dev.springbox.auth.auth.dto.RegisterResponse;
import dev.springbox.auth.user.Role;
import dev.springbox.auth.user.UserEntity;
import dev.springbox.auth.user.UserRepository;
import dev.springbox.auth.user.UserStatus;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AuthFlowType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ConfirmSignUpRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.InitiateAuthRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.SignUpRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.SignUpResponse;

@Service
@ConditionalOnProperty(name = "app.aws.cognito.enabled", havingValue = "true")
public class CognitoAuthProvider implements AuthProvider {

    private final CognitoIdentityProviderClient cognitoClient;
    private final UserRepository userRepository;
    private final String clientId;

    public CognitoAuthProvider(
            UserRepository userRepository,
            @Value("${app.aws.region:eu-north-1}") String region,
            @Value("${app.aws.cognito.client-id}") String clientId
    ) {
        this.userRepository = userRepository;
        this.clientId = clientId;
        this.cognitoClient = CognitoIdentityProviderClient.builder()
                .region(Region.of(region))
                .build();
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Self-registration as ADMIN is not allowed");
        }
        SignUpResponse signUpResponse = cognitoClient.signUp(SignUpRequest.builder()
                .clientId(clientId)
                .username(request.email())
                .password(request.password())
                .userAttributes(List.of(
                        AttributeType.builder().name("email").value(request.email()).build(),
                        AttributeType.builder().name("name").value(request.fullName()).build()
                ))
                .build());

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
        cognitoClient.confirmSignUp(ConfirmSignUpRequest.builder()
                .clientId(clientId)
                .username(request.email())
                .confirmationCode(request.code())
                .build());
    }

    @Override
    public AuthTokensResource login(LoginRequest request) {
        var response = cognitoClient.initiateAuth(InitiateAuthRequest.builder()
                .authFlow(AuthFlowType.USER_PASSWORD_AUTH)
                .clientId(clientId)
                .authParameters(Map.of(
                        "USERNAME", request.email(),
                        "PASSWORD", request.password()
                ))
                .build());

        var result = response.authenticationResult();
        return new AuthTokensResource(
                result.accessToken(),
                result.idToken(),
                result.refreshToken(),
                result.expiresIn()
        );
    }

    @Override
    public AuthTokensResource refresh(String refreshToken) {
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
    }
}
