package tn.esprit.splitpay.user.entity;

/**
 * Membership status. Leaving keeps the row with LEFT so history is preserved.
 * PENDING is a join request waiting for the owner: it gives no access to the group.
 * A declined or withdrawn request becomes LEFT and can be sent again.
 */
public enum MemberStatus {
    PENDING,
    ACTIVE,
    LEFT
}
