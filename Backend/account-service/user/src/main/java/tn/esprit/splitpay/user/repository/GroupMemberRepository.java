package tn.esprit.splitpay.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.splitpay.user.entity.GroupMember;
import tn.esprit.splitpay.user.entity.MemberRole;
import tn.esprit.splitpay.user.entity.MemberStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GroupMemberRepository extends JpaRepository<GroupMember, UUID> {

    Optional<GroupMember> findByGroupIdAndUserId(UUID groupId, UUID userId);

    List<GroupMember> findByGroupIdAndStatusOrderByJoinedAtAsc(UUID groupId, MemberStatus status);

    List<GroupMember> findByUserIdAndStatus(UUID userId, MemberStatus status);

    boolean existsByGroupIdAndUserIdAndStatus(UUID groupId, UUID userId, MemberStatus status);

    long countByGroupIdAndStatus(UUID groupId, MemberStatus status);

    /** Used to forbid the last OWNER from leaving the group. */
    long countByGroupIdAndRoleAndStatus(UUID groupId, MemberRole role, MemberStatus status);
}
