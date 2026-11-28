package tn.esprit.splitpay.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.splitpay.user.entity.User;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Resolves the JWT subject ("sub" claim) to a SplitPay profile. */
    Optional<User> findByKeycloakId(String keycloakId);

    boolean existsByKeycloakId(String keycloakId);

    boolean existsByEmail(String email);
}
