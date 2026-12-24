package tn.esprit.splitpay.user.repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import tn.esprit.splitpay.user.dto.JoinRequestResponse;
import tn.esprit.splitpay.user.entity.GroupMember;

import java.util.List;
import java.util.UUID;

/** Read side of the join requests, which are PENDING rows of {@code group_members}. */
public interface JoinRequestRepository extends Repository<GroupMember, UUID> {

    /** Pending requests of every group owned by this user, oldest first. */
    @Query("""
            select new tn.esprit.splitpay.user.dto.JoinRequestResponse(
                g.id, g.name, u.id, u.firstName, u.lastName, u.email, m.joinedAt)
            from GroupMember m
            join Group g on g.id = m.groupId
            join User u on u.id = m.userId
            where g.ownerId = :ownerId
              and m.status = tn.esprit.splitpay.user.entity.MemberStatus.PENDING
            order by m.joinedAt
            """)
    List<JoinRequestResponse> findPendingForOwner(@Param("ownerId") UUID ownerId);
}
