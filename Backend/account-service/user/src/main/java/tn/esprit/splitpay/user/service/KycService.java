package tn.esprit.splitpay.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.user.dto.CreateKycRequest;
import tn.esprit.splitpay.user.dto.KycRequestResponse;
import tn.esprit.splitpay.user.dto.KycReviewRequest;
import tn.esprit.splitpay.user.entity.KycRequest;
import tn.esprit.splitpay.user.entity.KycRequestStatus;
import tn.esprit.splitpay.user.entity.KycStatus;
import tn.esprit.splitpay.user.entity.User;
import tn.esprit.splitpay.user.exception.BadRequestException;
import tn.esprit.splitpay.user.exception.ConflictException;
import tn.esprit.splitpay.user.exception.ResourceNotFoundException;
import tn.esprit.splitpay.user.mapper.KycMapper;
import tn.esprit.splitpay.user.messaging.EventPublisher;
import tn.esprit.splitpay.user.messaging.EventTypes;
import tn.esprit.splitpay.user.messaging.payload.KycRejectedPayload;
import tn.esprit.splitpay.user.messaging.payload.KycValidatedPayload;
import tn.esprit.splitpay.user.repository.KycRequestRepository;
import tn.esprit.splitpay.user.repository.UserRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** KYC submissions and their review by an ADMIN. */
@Service
public class KycService {

    private final KycRequestRepository kycRequestRepository;
    private final UserRepository userRepository;
    private final KycMapper kycMapper;
    private final EventPublisher eventPublisher;

    public KycService(KycRequestRepository kycRequestRepository,
                      UserRepository userRepository,
                      KycMapper kycMapper,
                      EventPublisher eventPublisher) {
        this.kycRequestRepository = kycRequestRepository;
        this.userRepository = userRepository;
        this.kycMapper = kycMapper;
        this.eventPublisher = eventPublisher;
    }

    /** A user may only have one pending or validated submission at a time. */
    @Transactional
    public KycRequestResponse submit(User user, CreateKycRequest request) {
        boolean alreadyOpen = kycRequestRepository.existsByUserIdAndStatusIn(
                user.getId(), List.of(KycRequestStatus.PENDING, KycRequestStatus.VALIDATED));
        if (alreadyOpen) {
            throw new ConflictException(
                    "A KYC request is already pending or already validated for this account");
        }

        KycRequest kycRequest = new KycRequest();
        kycRequest.setId(UUID.randomUUID());
        kycRequest.setUserId(user.getId());
        kycRequest.setDocumentType(request.documentType());
        kycRequest.setDocumentNumber(request.documentNumber());
        kycRequest.setStatus(KycRequestStatus.PENDING);
        KycRequest saved = kycRequestRepository.save(kycRequest);

        user.setKycStatus(KycStatus.PENDING);
        userRepository.save(user);

        return kycMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<KycRequestResponse> findForReview(KycRequestStatus status) {
        KycRequestStatus effective = status == null ? KycRequestStatus.PENDING : status;
        return kycRequestRepository.findByStatusOrderByCreatedAtAsc(effective).stream()
                .map(kycMapper::toResponse)
                .toList();
    }

    /** ADMIN decision: validated or rejected, which fans out to wallet-service. */
    @Transactional
    public KycRequestResponse review(UUID kycRequestId, KycReviewRequest request, UUID reviewerId) {
        if (request.status() == KycRequestStatus.PENDING) {
            throw new BadRequestException(
                    "INVALID_KYC_DECISION", "A review can only set VALIDATED or REJECTED");
        }
        if (request.status() == KycRequestStatus.REJECTED
                && (request.rejectionReason() == null || request.rejectionReason().isBlank())) {
            throw new BadRequestException(
                    "MISSING_REJECTION_REASON", "rejectionReason is required when rejecting a request");
        }

        KycRequest kycRequest = kycRequestRepository.findById(kycRequestId)
                .orElseThrow(() -> new ResourceNotFoundException("No KYC request found with id " + kycRequestId));

        if (kycRequest.getStatus() != KycRequestStatus.PENDING) {
            throw new ConflictException(
                    "This KYC request has already been reviewed (" + kycRequest.getStatus() + ")");
        }

        kycRequest.setStatus(request.status());
        kycRequest.setRejectionReason(request.status() == KycRequestStatus.REJECTED
                ? request.rejectionReason()
                : null);
        kycRequest.setReviewedBy(reviewerId);
        kycRequest.setReviewedAt(Instant.now());
        KycRequest saved = kycRequestRepository.save(kycRequest);

        userRepository.findById(kycRequest.getUserId()).ifPresent(user -> {
            user.setKycStatus(request.status() == KycRequestStatus.VALIDATED
                    ? KycStatus.VALIDATED
                    : KycStatus.REJECTED);
            userRepository.save(user);
        });

        if (request.status() == KycRequestStatus.VALIDATED) {
            eventPublisher.publish(EventTypes.KYC_VALIDATED,
                    new KycValidatedPayload(saved.getUserId(), saved.getId()));
        } else {
            eventPublisher.publish(EventTypes.KYC_REJECTED,
                    new KycRejectedPayload(saved.getUserId(), saved.getId(), saved.getRejectionReason()));
        }

        return kycMapper.toResponse(saved);
    }
}
