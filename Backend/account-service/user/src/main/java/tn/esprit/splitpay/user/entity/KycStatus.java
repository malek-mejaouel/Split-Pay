package tn.esprit.splitpay.user.entity;

/** KYC state carried on the user profile. Mirrors the latest reviewed kyc_request. */
public enum KycStatus {
    NONE,
    PENDING,
    VALIDATED,
    REJECTED
}
