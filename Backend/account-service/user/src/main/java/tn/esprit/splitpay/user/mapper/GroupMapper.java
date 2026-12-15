package tn.esprit.splitpay.user.mapper;

import org.springframework.stereotype.Component;
import tn.esprit.splitpay.user.dto.GroupMemberResponse;
import tn.esprit.splitpay.user.dto.GroupResponse;
import tn.esprit.splitpay.user.entity.Group;
import tn.esprit.splitpay.user.entity.GroupMember;
import tn.esprit.splitpay.user.entity.User;

/** Entity -> DTO conversion for groups and their members. */
@Component
public class GroupMapper {

    public GroupResponse toResponse(Group group, long memberCount) {
        return new GroupResponse(
                group.getId(),
                group.getName(),
                group.getDescription(),
                group.getOwnerId(),
                memberCount,
                group.getCreatedAt()
        );
    }

    public GroupMemberResponse toMemberResponse(GroupMember member, User user) {
        return new GroupMemberResponse(
                member.getUserId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                member.getRole(),
                member.getStatus(),
                member.getJoinedAt()
        );
    }
}
