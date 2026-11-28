package tn.esprit.splitpay.user.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.splitpay.user.dto.KycRequestResponse;
import tn.esprit.splitpay.user.entity.KycRequest;

/** Entity -> DTO conversion for KYC submissions. */
@Component
public class KycMapper {

    public KycRequestResponse toResponse(KycRequest request) {
        return new KycRequestResponse(
                request.getId(),
                request.getUserId(),
                request.getDocumentType(),
                request.getDocumentNumber(),
                request.getStatus(),
                request.getRejectionReason(),
                request.getReviewedBy(),
                request.getReviewedAt(),
                request.getCreatedAt()
        );
    }
}
