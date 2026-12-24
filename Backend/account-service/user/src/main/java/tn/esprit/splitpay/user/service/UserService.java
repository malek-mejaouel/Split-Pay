package tn.esprit.splitpay.user.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.splitpay.user.dto.CreateUserRequest;
import tn.esprit.splitpay.user.dto.CurrentUserResponse;
import tn.esprit.splitpay.user.dto.KycStatusResponse;
import tn.esprit.splitpay.user.dto.UpdateUserRequest;
import tn.esprit.splitpay.user.dto.UserContactResponse;
import tn.esprit.splitpay.user.dto.UserResponse;
import tn.esprit.splitpay.user.entity.KycStatus;
import tn.esprit.splitpay.user.entity.User;
import tn.esprit.splitpay.user.entity.UserStatus;
import tn.esprit.splitpay.user.exception.ConflictException;
import tn.esprit.splitpay.user.exception.ResourceNotFoundException;
import tn.esprit.splitpay.user.exception.ServiceUnavailableException;
import tn.esprit.splitpay.user.exception.UnauthorizedException;
import tn.esprit.splitpay.user.mapper.UserMapper;
import tn.esprit.splitpay.user.messaging.EventPublisher;
import tn.esprit.splitpay.user.messaging.EventTypes;
import tn.esprit.splitpay.user.messaging.payload.UserRegisteredPayload;
import tn.esprit.splitpay.user.repository.UserRepository;
import tn.esprit.splitpay.user.security.CurrentUserProvider;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** User profiles. The identity itself (credentials, token) stays in Keycloak. */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final EventPublisher eventPublisher;
    private final WalletGateway walletGateway;
    private final CurrentUserProvider currentUserProvider;

    public UserService(UserRepository userRepository,
                       UserMapper userMapper,
                       EventPublisher eventPublisher,
                       WalletGateway walletGateway,
                       CurrentUserProvider currentUserProvider) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.eventPublisher = eventPublisher;
        this.walletGateway = walletGateway;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * Creates the SplitPay profile of the authenticated identity.
     * The Keycloak id comes from the token, never from the body.
     */
    @Transactional
    public UserResponse register(String keycloakId, CreateUserRequest request) {
        if (userRepository.existsByKeycloakId(keycloakId)) {
            throw new ConflictException("A SplitPay profile already exists for this identity");
        }

        String email = request.email().trim();
        if (currentUserProvider.isKeycloakAuthentication()
                && !currentUserProvider.hasVerifiedEmail(email)) {
            throw new UnauthorizedException(
                    "A verified Keycloak email matching the profile email is required");
        }

        Optional<User> matchingEmail = userRepository.findByEmailIgnoreCase(email);
        if (matchingEmail.isPresent()) {
            User existing = matchingEmail.get();
            if (!currentUserProvider.isKeycloakAuthentication()
                    || existing.getStatus() == UserStatus.CLOSED) {
                throw new ConflictException("This email is already used by another profile");
            }
            existing.setKeycloakId(keycloakId);
            return userMapper.toResponse(userRepository.save(existing));
        }

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setKeycloakId(keycloakId);
        user.setEmail(email);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone());
        user.setStatus(UserStatus.ACTIVE);
        user.setKycStatus(KycStatus.NONE);
        user.setWalletCreated(false);

        User saved = userRepository.save(user);

        eventPublisher.publish(EventTypes.USER_REGISTERED, new UserRegisteredPayload(
                saved.getId(), saved.getEmail(), saved.getFirstName(), saved.getLastName()));

        return userMapper.toResponse(saved);
    }

    /** GET /api/users/me - the profile is always returned, the balance degrades to null. */
    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(User user) {
        Optional<BigDecimal> balance = walletGateway.balanceOf(user.getId());
        return userMapper.toCurrentUser(user, balance.orElse(null), currentUserProvider.isAdmin());
    }

    @Transactional
    public CurrentUserResponse updateCurrentUser(User user, UpdateUserRequest request) {
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setPhone(request.phone());
        User saved = userRepository.save(user);
        return userMapper.toCurrentUser(saved, walletGateway.balanceOf(saved.getId()).orElse(null), currentUserProvider.isAdmin());
    }

    @Transactional(readOnly = true)
    public UserResponse findById(UUID id) {
        return userMapper.toResponse(requireUser(id));
    }

    /** ADMIN: every profile (active and closed), newest first. */
    @Transactional(readOnly = true)
    public List<UserResponse> listAll() {
        return userRepository.findAll().stream()
                .map(userMapper::toResponse)
                .toList();
    }

    /** ADMIN: creates a profile for an email-based development identity. */
    @Transactional
    public UserResponse createAsAdmin(CreateUserRequest request) {
        String email = request.email().trim();
        String keycloakId = email.toLowerCase(Locale.ROOT);
        if (userRepository.existsByKeycloakId(keycloakId)
                || userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("A profile already exists for this email identity");
        }

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setKeycloakId(keycloakId);
        user.setEmail(email);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank()
                ? null
                : request.phone().trim());
        user.setStatus(UserStatus.ACTIVE);
        user.setKycStatus(KycStatus.NONE);
        user.setWalletCreated(false);

        User saved = userRepository.save(user);
        eventPublisher.publish(EventTypes.USER_REGISTERED, new UserRegisteredPayload(
                saved.getId(), saved.getEmail(), saved.getFirstName(), saved.getLastName()));
        return userMapper.toResponse(saved);
    }

    /** ADMIN: profile identity and email remain owned by the identity provider. */
    @Transactional
    public UserResponse updateAsAdmin(UUID id, UpdateUserRequest request) {
        User user = requireUser(id);
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank()
                ? null
                : request.phone().trim());
        return userMapper.toResponse(userRepository.save(user));
    }

    /** ADMIN: close or reactivate a profile without deleting financial history. */
    @Transactional
    public UserResponse setStatusAsAdmin(UUID id, UserStatus status) {
        User user = requireUser(id);
        if (status == UserStatus.CLOSED && user.getStatus() != UserStatus.CLOSED) {
            User actingAdmin = currentUserProvider.requireCurrentUser();
            if (actingAdmin.getId().equals(user.getId())) {
                throw new ConflictException("The current administrator cannot close their own account");
            }
            closeUserSafely(user);
        } else {
            user.setStatus(status);
        }
        return userMapper.toResponse(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public KycStatusResponse kycStatusOf(UUID id) {
        User user = requireUser(id);
        return new KycStatusResponse(user.getId(), user.getKycStatus());
    }

    @Transactional(readOnly = true)
    public UserContactResponse contactOf(UUID id) {
        return userMapper.toContact(requireUser(id));
    }

    /**
     * Soft delete: the profile is closed, never removed, so history stays readable.
     * Refused while the wallet still holds money, and when the balance cannot be
     * checked at all (we must not lose money silently).
     */
    @Transactional
    public void closeCurrentUser(User user) {
        closeUserSafely(user);
    }

    private void closeUserSafely(User user) {
        Optional<BigDecimal> balance = walletGateway.balanceOf(user.getId());

        if (balance.isEmpty()) {
            throw new ServiceUnavailableException(
                    "The wallet balance could not be checked, the account was not closed");
        }
        if (balance.get().signum() > 0) {
            throw new ConflictException(
                    "The account cannot be closed while the wallet is not empty");
        }

        user.setStatus(UserStatus.CLOSED);
    }

    private User requireUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No user found with id " + id));
    }
}
