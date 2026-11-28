package tn.esprit.splitpay.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.splitpay.user.entity.KycRequest;
import tn.esprit.splitpay.user.entity.KycRequestStatus;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KycRequestRepository extends JpaRepository<KycRequest, UUID> {

    /** Guards against a second submission while one is PENDING or already VALIDATED. */
    boolean existsByUserIdAndStatusIn(UUID userId, Collection<KycRequestStatus> statuses);

    /** ADMIN review queue, oldest first. */
    List<KycRequest> findByStatusOrderByCreatedAtAsc(KycRequestStatus status);

    Optional<KycRequest> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);
}
