package tn.esprit.splitpay.user.service;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.user.dto.DiscoverableGroupResponse;
import tn.esprit.splitpay.user.dto.GroupMemberResponse;
import tn.esprit.splitpay.user.dto.JoinRequestResponse;
import tn.esprit.splitpay.user.entity.Group;
import tn.esprit.splitpay.user.entity.GroupMember;
import tn.esprit.splitpay.user.entity.MemberRole;
import tn.esprit.splitpay.user.entity.MemberStatus;
import tn.esprit.splitpay.user.entity.User;
import tn.esprit.splitpay.user.exception.ConflictException;
import tn.esprit.splitpay.user.exception.ForbiddenException;
import tn.esprit.splitpay.user.exception.ResourceNotFoundException;
import tn.esprit.splitpay.user.mapper.GroupMapper;
import tn.esprit.splitpay.user.messaging.EventPublisher;
import tn.esprit.splitpay.user.messaging.EventTypes;
import tn.esprit.splitpay.user.messaging.payload.GroupMemberAddedPayload;
import tn.esprit.splitpay.user.repository.GroupMemberRepository;
import tn.esprit.splitpay.user.repository.GroupRepository;
import tn.esprit.splitpay.user.repository.JoinRequestRepository;
import tn.esprit.splitpay.user.repository.UserRepository;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Asking to join a group, and the owner's answer.
 * A request is a PENDING membership: it gives no access until the owner approves it.
 */
@Service
public class JoinRequestService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final JoinRequestRepository joinRequestRepository;
    private final UserRepository userRepository;
    private final GroupMapper groupMapper;
    private final EventPublisher eventPublisher;

    public JoinRequestService(GroupRepository groupRepository,
                              GroupMemberRepository groupMemberRepository,
                              JoinRequestRepository joinRequestRepository,
                              UserRepository userRepository,
                              GroupMapper groupMapper,
                              EventPublisher eventPublisher) {
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.joinRequestRepository = joinRequestRepository;
        this.userRepository = userRepository;
        this.groupMapper = groupMapper;
        this.eventPublisher = eventPublisher;
    }

    /** Every group the caller is not a member of: name only, sorted by name. */
    @Transactional(readOnly = true)
    public List<DiscoverableGroupResponse> discover(UUID userId) {
        Set<UUID> joined = groupIdsOf(userId, MemberStatus.ACTIVE);
        Set<UUID> requested = groupIdsOf(userId, MemberStatus.PENDING);

        return groupRepository.findAll(Sort.by("name")).stream()
                .filter(group -> !joined.contains(group.getId()))
                .map(group -> new DiscoverableGroupResponse(
                        group.getId(), group.getName(), requested.contains(group.getId())))
                .toList();
    }

    /** (group_id, user_id) is unique: somebody who left or was declined reuses the same row. */
    @Transactional
    public void request(UUID groupId, UUID userId) {
        requireGroup(groupId);

        GroupMember membership = groupMemberRepository.findByGroupIdAndUserId(groupId, userId)
                .orElseGet(() -> {
                    GroupMember created = new GroupMember();
                    created.setId(UUID.randomUUID());
                    created.setGroupId(groupId);
                    created.setUserId(userId);
                    return created;
                });
        if (membership.getStatus() == MemberStatus.ACTIVE) {
            throw new ConflictException("You are already a member of this group");
        }
        if (membership.getStatus() == MemberStatus.PENDING) {
            throw new ConflictException("You already asked to join this group");
        }

        membership.setRole(MemberRole.MEMBER);
        membership.setStatus(MemberStatus.PENDING);
        membership.setJoinedAt(Instant.now());
        groupMemberRepository.save(membership);
    }

    @Transactional(readOnly = true)
    public List<JoinRequestResponse> toReview(UUID ownerId) {
        return joinRequestRepository.findPendingForOwner(ownerId);
    }

    @Transactional
    public GroupMemberResponse approve(UUID groupId, UUID callerId, UUID userId) {
        requireOwner(requireGroup(groupId), callerId);

        GroupMember request = requirePending(groupId, userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No user found with id " + userId));
        request.setStatus(MemberStatus.ACTIVE);
        request.setJoinedAt(Instant.now());
        GroupMember saved = groupMemberRepository.save(request);
        eventPublisher.publish(EventTypes.GROUP_MEMBER_ADDED,
                new GroupMemberAddedPayload(groupId, userId, callerId));

        return groupMapper.toMemberResponse(saved, user);
    }

    /** The owner declines a request, or the requester withdraws it. */
    @Transactional
    public void remove(UUID groupId, UUID callerId, UUID userId) {
        Group group = requireGroup(groupId);
        if (!callerId.equals(userId)) {
            requireOwner(group, callerId);
        }

        GroupMember request = requirePending(groupId, userId);
        request.setStatus(MemberStatus.LEFT);
        groupMemberRepository.save(request);
    }

    private Set<UUID> groupIdsOf(UUID userId, MemberStatus status) {
        return groupMemberRepository.findByUserIdAndStatus(userId, status).stream()
                .map(GroupMember::getGroupId)
                .collect(Collectors.toSet());
    }

    /** Only PENDING rows: an active member can never be changed through a request. */
    private GroupMember requirePending(UUID groupId, UUID userId) {
        return groupMemberRepository.findByGroupIdAndUserId(groupId, userId)
                .filter(existing -> existing.getStatus() == MemberStatus.PENDING)
                .orElseThrow(() -> new ResourceNotFoundException("No pending join request for this user"));
    }

    private Group requireGroup(UUID groupId) {
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("No group found with id " + groupId));
    }

    private void requireOwner(Group group, UUID userId) {
        if (!group.getOwnerId().equals(userId)) {
            throw new ForbiddenException("Only the owner of the group can perform this action");
        }
    }
}
