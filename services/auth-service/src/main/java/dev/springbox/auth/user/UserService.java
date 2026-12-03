package dev.springbox.auth.user;

import dev.springbox.auth.user.dto.UserResource;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Returns the current user's profile, creating it in PostgreSQL on first authenticated request (JIT provisioning).
     */
    @Transactional
    public UserResource getOrCreateCurrentUser(Jwt jwt) {
        String sub = jwt.getSubject();
        return userRepository.findByCognitoSub(sub)
                .map(UserResource::from)
                .orElseGet(() -> UserResource.from(provisionUser(jwt)));
    }

    @Transactional
    public UserResource updateProfile(Jwt jwt, String fullName) {
        UserEntity user = userRepository.findByCognitoSub(jwt.getSubject())
                .orElseGet(() -> provisionUser(jwt));
        user.setFullName(fullName.trim());
        return UserResource.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public Page<UserResource> listUsers(Pageable pageable) {
        return userRepository.findAll(pageable).map(UserResource::from);
    }

    @Transactional
    public UserResource updateRole(UUID userId, Role newRole) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        user.setRole(newRole);
        return UserResource.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public Role resolveRoleForSub(String sub, List<String> cognitoGroups) {
        return userRepository.findByCognitoSub(sub)
                .map(UserEntity::getRole)
                .orElseGet(() -> extractRoleFromGroups(cognitoGroups));
    }

    private UserEntity provisionUser(Jwt jwt) {
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            email = jwt.getSubject() + "@local.springbox.dev";
        }
        String fullName = jwt.getClaimAsString("name");
        Role role = extractRoleFromGroups(jwt.getClaimAsStringList("cognito:groups"));
        UserEntity entity = new UserEntity(
                UUID.randomUUID(),
                jwt.getSubject(),
                email,
                fullName,
                role,
                UserStatus.ACTIVE
        );
        return userRepository.save(entity);
    }

    private Role extractRoleFromGroups(List<String> groups) {
        if (groups == null || groups.isEmpty()) {
            return Role.BUYER;
        }
        if (groups.contains(Role.ADMIN.name())) {
            return Role.ADMIN;
        }
        if (groups.contains(Role.SELLER.name())) {
            return Role.SELLER;
        }
        return Role.BUYER;
    }
}
