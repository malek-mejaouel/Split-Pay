package tn.esprit.splitpay.user.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import tn.esprit.splitpay.user.dto.DiscoverableGroupResponse;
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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JoinRequestServiceTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID STUDENT = UUID.randomUUID();

    @Mock GroupRepository groups;
    @Mock GroupMemberRepository members;
    @Mock JoinRequestRepository requests;
    @Mock UserRepository users;
    @Mock EventPublisher events;

    private JoinRequestService service;
    private Group group;

    @BeforeEach
    void setUp() {
        service = new JoinRequestService(groups, members, requests, users, new GroupMapper(), events);
        group = group("Maple House");
        lenient().when(groups.findById(group.getId())).thenReturn(Optional.of(group));
        lenient().when(members.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void discoverHidesMyGroupsAndFlagsPendingOnes() {
        Group mine = group("Mine");
        Group other = group("Other");
        when(groups.findAll(any(Sort.class))).thenReturn(List.of(group, mine, other));
        when(members.findByUserIdAndStatus(STUDENT, MemberStatus.ACTIVE))
                .thenReturn(List.of(membership(mine, MemberStatus.ACTIVE)));
        when(members.findByUserIdAndStatus(STUDENT, MemberStatus.PENDING))
                .thenReturn(List.of(membership(group, MemberStatus.PENDING)));

        assertThat(service.discover(STUDENT)).containsExactly(
                new DiscoverableGroupResponse(group.getId(), "Maple House", true),
                new DiscoverableGroupResponse(other.getId(), "Other", false));
    }

    @Test
    void askingCreatesAPendingMembershipAndAnnouncesNobody() {
        existing(null);
        service.request(group.getId(), STUDENT);

        ArgumentCaptor<GroupMember> saved = ArgumentCaptor.forClass(GroupMember.class);
        verify(members).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(STUDENT);
        assertThat(saved.getValue().getStatus()).isEqualTo(MemberStatus.PENDING);
        assertThat(saved.getValue().getRole()).isEqualTo(MemberRole.MEMBER);
        verify(events, never()).publish(any(), any());
    }

    @Test
    void unknownGroupIsNotFound() {
        assertThatThrownBy(() -> service.request(UUID.randomUUID(), STUDENT))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void cannotAskTwice() {
        existing(MemberStatus.PENDING);
        assertThatThrownBy(() -> service.request(group.getId(), STUDENT)).isInstanceOf(ConflictException.class);
    }

    @Test
    void memberCannotAsk() {
        existing(MemberStatus.ACTIVE);
        assertThatThrownBy(() -> service.request(group.getId(), STUDENT)).isInstanceOf(ConflictException.class);
    }

    @Test
    void canAskAgainAfterLeavingWithTheSameRow() {
        GroupMember membership = existing(MemberStatus.LEFT);
        service.request(group.getId(), STUDENT);
        assertThat(membership.getStatus()).isEqualTo(MemberStatus.PENDING);
        verify(members).save(membership);
    }

    @Test
    void ownerApproves() {
        GroupMember membership = existing(MemberStatus.PENDING);
        when(users.findById(STUDENT)).thenReturn(Optional.of(new User()));
        service.approve(group.getId(), OWNER, STUDENT);
        assertThat(membership.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        verify(events).publish(EventTypes.GROUP_MEMBER_ADDED,
                new GroupMemberAddedPayload(group.getId(), STUDENT, OWNER));
    }

    @Test
    void requesterCannotApproveThemselves() {
        assertThatThrownBy(() -> service.approve(group.getId(), STUDENT, STUDENT))
                .isInstanceOf(ForbiddenException.class);
        verify(members, never()).save(any());
    }

    @Test
    void onlyAPendingRequestCanBeApproved() {
        existing(MemberStatus.LEFT);
        assertThatThrownBy(() -> service.approve(group.getId(), OWNER, STUDENT))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void ownerDeclines() {
        GroupMember membership = existing(MemberStatus.PENDING);
        service.remove(group.getId(), OWNER, STUDENT);
        assertThat(membership.getStatus()).isEqualTo(MemberStatus.LEFT);
    }

    @Test
    void requesterWithdraws() {
        GroupMember membership = existing(MemberStatus.PENDING);
        service.remove(group.getId(), STUDENT, STUDENT);
        assertThat(membership.getStatus()).isEqualTo(MemberStatus.LEFT);
    }

    @Test
    void strangerCannotDeleteARequest() {
        assertThatThrownBy(() -> service.remove(group.getId(), UUID.randomUUID(), STUDENT))
                .isInstanceOf(ForbiddenException.class);
        verify(members, never()).save(any());
    }

    @Test
    void activeMemberIsNeverRemovedThroughARequest() {
        existing(MemberStatus.ACTIVE);
        assertThatThrownBy(() -> service.remove(group.getId(), OWNER, STUDENT))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(members, never()).save(any());
    }

    private GroupMember existing(MemberStatus status) {
        GroupMember membership = status == null ? null : membership(group, status);
        when(members.findByGroupIdAndUserId(group.getId(), STUDENT)).thenReturn(Optional.ofNullable(membership));
        return membership;
    }

    private static Group group(String name) {
        Group group = new Group();
        group.setId(UUID.randomUUID());
        group.setName(name);
        group.setOwnerId(OWNER);
        return group;
    }

    private static GroupMember membership(Group group, MemberStatus status) {
        GroupMember membership = new GroupMember();
        membership.setId(UUID.randomUUID());
        membership.setGroupId(group.getId());
        membership.setUserId(STUDENT);
        membership.setRole(MemberRole.MEMBER);
        membership.setStatus(status);
        return membership;
    }
}
