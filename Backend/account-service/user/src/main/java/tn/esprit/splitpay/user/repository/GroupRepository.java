package tn.esprit.splitpay.user.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.esprit.splitpay.user.entity.Group;
import tn.esprit.splitpay.user.entity.MemberStatus;

import java.util.List;
import java.util.UUID;

public interface GroupRepository extends JpaRepository<Group, UUID> {

    /** Groups the user is an active member of, newest first. */
    @Query("""
            select g from Group g
            where g.id in (
                select m.groupId from GroupMember m
                where m.userId = :userId and m.status = :status
            )
            order by g.createdAt desc
            """)
    List<Group> findActiveGroupsOfUser(@Param("userId") UUID userId,
                                       @Param("status") MemberStatus status);
}
