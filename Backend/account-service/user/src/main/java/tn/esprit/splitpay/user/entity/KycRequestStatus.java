package tn.esprit.splitpay.user.entity;

/** Status of a single KYC submission. A request is always created in PENDING. */
public enum KycRequestStatus {
    PENDING,
    VALIDATED,
    REJECTED
}
