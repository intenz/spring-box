package dev.springbox.auth.user.dto;

import dev.springbox.auth.user.Role;
import dev.springbox.auth.user.UserEntity;
import dev.springbox.auth.user.UserStatus;
import java.time.Instant;
import java.util.UUID;

public record UserResource(
        UUID id,
        String email,
        String fullName,
        Role role,
        UserStatus status,
        Instant createdAt
) {
    public static UserResource from(UserEntity entity) {
        return new UserResource(
                entity.getId(),
                entity.getEmail(),
                entity.getFullName(),
                entity.getRole(),
                entity.getStatus(),
                entity.getCreatedAt()
        );
    }
}
