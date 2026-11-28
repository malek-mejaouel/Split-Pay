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
import tn.esprit.splitpay.user.mapper.UserMapper;
import tn.esprit.splitpay.user.messaging.EventPublisher;
import tn.esprit.splitpay.user.messaging.EventTypes;
import tn.esprit.splitpay.user.messaging.payload.UserRegisteredPayload;
import tn.esprit.splitpay.user.repository.UserRepository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** User profiles. The identity itself (credentials, token) stays in Keycloak. */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final UserMapper userMapper;
    private final EventPublisher eventPublisher;
    private final WalletGateway walletGateway;

    public UserService(UserRepository userRepository,
                       UserMapper userMapper,
                       EventPublisher eventPublisher,
                       WalletGateway walletGateway) {
        this.userRepository = userRepository;
        this.userMapper = userMapper;
        this.eventPublisher = eventPublisher;
        this.walletGateway = walletGateway;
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
        if (userRepository.existsByEmail(request.email())) {
            throw new ConflictException("This email is already used by another profile");
        }

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setKeycloakId(keycloakId);
        user.setEmail(request.email());
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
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
        return userMapper.toCurrentUser(user, balance.orElse(null));
    }

    @Transactional
    public CurrentUserResponse updateCurrentUser(User user, UpdateUserRequest request) {
        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setPhone(request.phone());
        User saved = userRepository.save(user);
        return userMapper.toCurrentUser(saved, walletGateway.balanceOf(saved.getId()).orElse(null));
    }

    @Transactional(readOnly = true)
    public UserResponse findById(UUID id) {
        return userMapper.toResponse(requireUser(id));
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
        userRepository.save(user);
    }

    private User requireUser(UUID id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("No user found with id " + id));
    }
}
