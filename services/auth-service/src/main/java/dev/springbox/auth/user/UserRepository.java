package dev.springbox.auth.user;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByCognitoSub(String cognitoSub);

    Optional<UserEntity> findByEmail(String email);

    boolean existsByEmail(String email);
}
