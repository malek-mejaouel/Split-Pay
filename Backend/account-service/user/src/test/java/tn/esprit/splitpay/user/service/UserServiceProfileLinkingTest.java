package tn.esprit.splitpay.user.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.esprit.splitpay.user.dto.CreateUserRequest;
import tn.esprit.splitpay.user.dto.UserResponse;
import tn.esprit.splitpay.user.entity.KycStatus;
import tn.esprit.splitpay.user.entity.User;
import tn.esprit.splitpay.user.entity.UserStatus;
import tn.esprit.splitpay.user.exception.UnauthorizedException;
import tn.esprit.splitpay.user.mapper.UserMapper;
import tn.esprit.splitpay.user.messaging.EventPublisher;
import tn.esprit.splitpay.user.messaging.EventTypes;
import tn.esprit.splitpay.user.repository.UserRepository;
import tn.esprit.splitpay.user.security.CurrentUserProvider;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceProfileLinkingTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private UserMapper userMapper;
    @Mock
    private EventPublisher eventPublisher;
    @Mock
    private WalletGateway walletGateway;
    @Mock
    private CurrentUserProvider currentUserProvider;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository, userMapper, eventPublisher, walletGateway, currentUserProvider);
    }

    @Test
    void register_withVerifiedEmail_linksTheExistingProfile() {
        CreateUserRequest request = new CreateUserRequest("Alice@Splitpay.tn", "Alice", "Doe", null);
        User existing = existingProfile("alice@splitpay.tn", "old-key");

        when(userRepository.existsByKeycloakId("kc-1")).thenReturn(false);
        when(currentUserProvider.isKeycloakAuthentication()).thenReturn(true);
        when(currentUserProvider.hasVerifiedEmail("Alice@Splitpay.tn")).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("Alice@Splitpay.tn")).thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);
        UserResponse mapped = new UserResponse(existing.getId(), existing.getEmail(), "Alice", "Doe",
                null, UserStatus.ACTIVE, KycStatus.NONE, null, null);
        when(userMapper.toResponse(existing)).thenReturn(mapped);

        UserResponse result = userService.register("kc-1", request);

        assertThat(existing.getKeycloakId()).isEqualTo("kc-1");
        assertThat(result).isSameAs(mapped);
        verify(eventPublisher, never()).publish(eq(EventTypes.USER_REGISTERED), any());
    }

    @Test
    void register_withoutVerifiedEmail_isRejected() {
        CreateUserRequest request = new CreateUserRequest("alice@splitpay.tn", "Alice", "Doe", null);

        when(userRepository.existsByKeycloakId("kc-1")).thenReturn(false);
        when(currentUserProvider.isKeycloakAuthentication()).thenReturn(true);
        when(currentUserProvider.hasVerifiedEmail("alice@splitpay.tn")).thenReturn(false);

        assertThatThrownBy(() -> userService.register("kc-1", request))
                .isInstanceOf(UnauthorizedException.class);
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void register_withVerifiedEmailAndNoMatch_createsANewProfile() {
        CreateUserRequest request = new CreateUserRequest("new@splitpay.tn", "New", "User", null);

        when(userRepository.existsByKeycloakId("kc-2")).thenReturn(false);
        when(currentUserProvider.isKeycloakAuthentication()).thenReturn(true);
        when(currentUserProvider.hasVerifiedEmail("new@splitpay.tn")).thenReturn(true);
        when(userRepository.findByEmailIgnoreCase("new@splitpay.tn")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(userMapper.toResponse(any(User.class))).thenReturn(
                new UserResponse(UUID.randomUUID(), "new@splitpay.tn", "New", "User",
                        null, UserStatus.ACTIVE, KycStatus.NONE, null, null));

        userService.register("kc-2", request);

        verify(userRepository).save(org.mockito.ArgumentMatchers.argThat(
                user -> "kc-2".equals(user.getKeycloakId()) && user.getStatus() == UserStatus.ACTIVE));
        verify(eventPublisher).publish(eq(EventTypes.USER_REGISTERED), any());
    }

    private static User existingProfile(String email, String keycloakId) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail(email);
        user.setFirstName("Alice");
        user.setLastName("Doe");
        user.setKeycloakId(keycloakId);
        user.setStatus(UserStatus.ACTIVE);
        user.setKycStatus(KycStatus.NONE);
        return user;
    }
}
