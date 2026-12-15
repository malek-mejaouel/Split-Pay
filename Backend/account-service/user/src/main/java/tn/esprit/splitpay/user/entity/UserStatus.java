package tn.esprit.splitpay.user.entity;

/** Lifecycle of a profile. CLOSED is a soft delete: the row is never physically removed. */
public enum UserStatus {
    ACTIVE,
    CLOSED
}
