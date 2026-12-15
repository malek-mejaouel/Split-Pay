package tn.esprit.splitpay.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Sort;
import tn.esprit.splitpay.user.dto.AddGroupMemberRequest;
import tn.esprit.splitpay.user.dto.CreateGroupRequest;
import tn.esprit.splitpay.user.dto.GroupMemberResponse;
import tn.esprit.splitpay.user.dto.GroupResponse;
import tn.esprit.splitpay.user.dto.UpdateGroupRequest;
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
import tn.esprit.splitpay.user.messaging.payload.GroupCreatedPayload;
import tn.esprit.splitpay.user.messaging.payload.GroupMemberAddedPayload;
import tn.esprit.splitpay.user.repository.GroupMemberRepository;
import tn.esprit.splitpay.user.repository.GroupRepository;
import tn.esprit.splitpay.user.repository.UserRepository;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Groups ("colocations") and their membership.
 * Every read and write is scoped to the caller: a student only ever sees the
 * groups he is an active member of, and only the owner may modify a group.
 */
@Service
public class GroupService {

    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final UserRepository userRepository;
    private final GroupMapper groupMapper;
    private final EventPublisher eventPublisher;

    public GroupService(GroupRepository groupRepository,
                        GroupMemberRepository groupMemberRepository,
                        UserRepository userRepository,
                        GroupMapper groupMapper,
                        EventPublisher eventPublisher) {
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.userRepository = userRepository;
        this.groupMapper = groupMapper;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public GroupResponse create(UUID ownerId, CreateGroupRequest request) {
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setName(request.name());
        group.setDescription(request.description());
        group.setOwnerId(ownerId);
        Group saved = groupRepository.save(group);

        GroupMember membership = new GroupMember();
        membership.setId(UUID.randomUUID());
        membership.setGroupId(saved.getId());
        membership.setUserId(ownerId);
        membership.setRole(MemberRole.OWNER);
        membership.setStatus(MemberStatus.ACTIVE);
        groupMemberRepository.save(membership);

        String ownerName = userRepository.findById(ownerId)
                .map(user -> (user.getFirstName() + " " + user.getLastName()).trim())
                .orElse("A user");
        eventPublisher.publish(EventTypes.GROUP_CREATED,
                new GroupCreatedPayload(saved.getId(), saved.getName(), ownerId, ownerName));

        return groupMapper.toResponse(saved, 1L);
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> listMine(UUID userId) {
        return groupRepository.findActiveGroupsOfUser(userId, MemberStatus.ACTIVE).stream()
                .map(group -> groupMapper.toResponse(
                        group, groupMemberRepository.countByGroupIdAndStatus(group.getId(), MemberStatus.ACTIVE)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> listAll() {
        return groupRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt")).stream()
                .map(group -> groupMapper.toResponse(
                        group, groupMemberRepository.countByGroupIdAndStatus(group.getId(), MemberStatus.ACTIVE)))
                .toList();
    }

    @Transactional(readOnly = true)
    public GroupResponse get(UUID groupId, UUID userId) {
        Group group = requireMembership(groupId, userId);
        return groupMapper.toResponse(
                group, groupMemberRepository.countByGroupIdAndStatus(groupId, MemberStatus.ACTIVE));
    }

    @Transactional
    public GroupResponse update(UUID groupId, UUID userId, UpdateGroupRequest request) {
        Group group = requireGroup(groupId);
        requireOwner(group, userId);

        return updateGroup(group, request);
    }

    @Transactional
    public GroupResponse updateAsAdmin(UUID groupId, UpdateGroupRequest request) {
        return updateGroup(requireGroup(groupId), request);
    }

    /** Memberships are removed by the database cascade (FK on group_id). */
    @Transactional
    public void delete(UUID groupId, UUID userId) {
        Group group = requireGroup(groupId);
        requireOwner(group, userId);
        groupRepository.delete(group);
    }

    @Transactional(readOnly = true)
    public List<GroupMemberResponse> members(UUID groupId, UUID userId) {
        requireMembership(groupId, userId);
        return listMembers(groupId);
    }

    @Transactional(readOnly = true)
    public List<GroupMemberResponse> membersAsAdmin(UUID groupId) {
        requireGroup(groupId);
        return listMembers(groupId);
    }

    private List<GroupMemberResponse> listMembers(UUID groupId) {
        List<GroupMember> memberships = groupMemberRepository
                .findByGroupIdAndStatusOrderByJoinedAtAsc(groupId, MemberStatus.ACTIVE);
        if (memberships.isEmpty()) {
            return List.of();
        }

        Map<UUID, User> users = userRepository.findAllById(
                        memberships.stream().map(GroupMember::getUserId).toList()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return memberships.stream()
                .filter(membership -> users.containsKey(membership.getUserId()))
                .map(membership -> groupMapper.toMemberResponse(membership, users.get(membership.getUserId())))
                .toList();
    }

    @Transactional
    public GroupMemberResponse addMember(UUID groupId, UUID requesterId, AddGroupMemberRequest request) {
        Group group = requireGroup(groupId);
        requireOwner(group, requesterId);
        return addMemberToGroup(groupId, requesterId, request);
    }

    @Transactional
    public GroupMemberResponse addMemberAsAdmin(UUID groupId, UUID requesterId, AddGroupMemberRequest request) {
        requireGroup(groupId);
        return addMemberToGroup(groupId, requesterId, request);
    }

    private GroupMemberResponse addMemberToGroup(UUID groupId, UUID requesterId, AddGroupMemberRequest request) {
        User targetUser = request.userId() != null
                ? userRepository.findById(request.userId())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "No user found with id " + request.userId()))
                : userRepository.findByEmailIgnoreCase(request.email().trim())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "No registered user found with email " + request.email()));
        UUID targetUserId = targetUser.getId();

        GroupMember membership = groupMemberRepository
                .findByGroupIdAndUserId(groupId, targetUserId)
                .map(existing -> {
                    if (existing.getStatus() == MemberStatus.ACTIVE) {
                        throw new ConflictException("This user is already a member of the group");
                    }
                    // Re-inviting somebody who left reactivates the existing row (unique group_id, user_id).
                    existing.setStatus(MemberStatus.ACTIVE);
                    existing.setRole(MemberRole.MEMBER);
                    existing.setJoinedAt(Instant.now());
                    return existing;
                })
                .orElseGet(() -> {
                    GroupMember created = new GroupMember();
                    created.setId(UUID.randomUUID());
                    created.setGroupId(groupId);
                    created.setUserId(targetUserId);
                    created.setRole(MemberRole.MEMBER);
                    created.setStatus(MemberStatus.ACTIVE);
                    return created;
                });

        GroupMember saved = groupMemberRepository.save(membership);
        eventPublisher.publish(EventTypes.GROUP_MEMBER_ADDED,
                new GroupMemberAddedPayload(groupId, targetUserId, requesterId));

        return groupMapper.toMemberResponse(saved, requireUser(targetUserId));
    }

    /**
     * The owner removes somebody, or a member removes himself.
     * The owner can never leave his own group: he must delete it instead.
     */
    @Transactional
    public void removeMember(UUID groupId, UUID requesterId, UUID targetUserId) {
        Group group = requireGroup(groupId);

        if (!requesterId.equals(targetUserId)) {
            requireOwner(group, requesterId);
        }

        removeActiveMember(groupId, targetUserId);
    }

    @Transactional
    public void removeMemberAsAdmin(UUID groupId, UUID targetUserId) {
        requireGroup(groupId);
        removeActiveMember(groupId, targetUserId);
    }

    private void removeActiveMember(UUID groupId, UUID targetUserId) {
        GroupMember membership = groupMemberRepository.findByGroupIdAndUserId(groupId, targetUserId)
                .filter(existing -> existing.getStatus() == MemberStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "This user is not an active member of the group"));

        if (membership.getRole() == MemberRole.OWNER) {
            throw new ConflictException("The owner cannot leave the group, delete the group instead");
        }

        membership.setStatus(MemberStatus.LEFT);
        groupMemberRepository.save(membership);
    }

    private GroupResponse updateGroup(Group group, UpdateGroupRequest request) {
        group.setName(request.name());
        group.setDescription(request.description());
        Group saved = groupRepository.save(group);
        return groupMapper.toResponse(
                saved, groupMemberRepository.countByGroupIdAndStatus(group.getId(), MemberStatus.ACTIVE));
    }

    private Group requireGroup(UUID groupId) {
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("No group found with id " + groupId));
    }

    private Group requireMembership(UUID groupId, UUID userId) {
        Group group = requireGroup(groupId);
        if (!groupMemberRepository.existsByGroupIdAndUserIdAndStatus(groupId, userId, MemberStatus.ACTIVE)) {
            throw new ForbiddenException("You are not a member of this group");
        }
        return group;
    }

    private void requireOwner(Group group, UUID userId) {
        if (!group.getOwnerId().equals(userId)) {
            throw new ForbiddenException("Only the owner of the group can perform this action");
        }
    }

    private User requireUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No user found with id " + userId));
    }
}
