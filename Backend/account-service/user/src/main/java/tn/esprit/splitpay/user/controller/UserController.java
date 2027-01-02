package tn.esprit.splitpay.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.user.auth.KeycloakAuthService;
import tn.esprit.splitpay.user.dto.ChangePasswordRequest;
import tn.esprit.splitpay.user.dto.CreateUserRequest;
import tn.esprit.splitpay.user.dto.AdminUserStatusRequest;
import tn.esprit.splitpay.user.dto.CurrentUserResponse;
import tn.esprit.splitpay.user.dto.KycStatusResponse;
import tn.esprit.splitpay.user.dto.UpdateUserRequest;
import tn.esprit.splitpay.user.dto.UserContactResponse;
import tn.esprit.splitpay.user.dto.UserResponse;
import tn.esprit.splitpay.user.security.CurrentUserProvider;
import tn.esprit.splitpay.user.service.UserService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(value = "/api/users", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Users", description = "SplitPay profiles of the authenticated identity")
public class UserController {

    private final UserService userService;
    private final CurrentUserProvider currentUserProvider;
    private final KeycloakAuthService keycloakAuthService;

    public UserController(UserService userService,
                          CurrentUserProvider currentUserProvider,
                          KeycloakAuthService keycloakAuthService) {
        this.userService = userService;
        this.currentUserProvider = currentUserProvider;
        this.keycloakAuthService = keycloakAuthService;
    }

    @PostMapping
    @Operation(summary = "Create my profile",
            description = "Creates the SplitPay profile of the authenticated identity and publishes user.registered.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Profile created"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content),
            @ApiResponse(responseCode = "409", description = "A profile already exists for this identity or this email", content = @Content)
    })
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        String keycloakId = currentUserProvider.keycloakId();
        UserResponse created = userService.register(keycloakId, request);
        return ResponseEntity.created(URI.create("/api/users/" + created.id())).body(created);
    }

    @GetMapping("/me")
    @Operation(summary = "My profile",
            description = "Returns my profile with my wallet balance. The balance is null if wallet-service is unreachable.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile and balance"),
            @ApiResponse(responseCode = "404", description = "No profile yet for this identity", content = @Content)
    })
    public CurrentUserResponse me() {
        return userService.currentUser(currentUserProvider.requireCurrentUser());
    }

    @PutMapping("/me")
    @Operation(summary = "Update my profile")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile updated"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content),
            @ApiResponse(responseCode = "404", description = "No profile yet for this identity", content = @Content)
    })
    public CurrentUserResponse updateMe(@Valid @RequestBody UpdateUserRequest request) {
        return userService.updateCurrentUser(currentUserProvider.requireCurrentUser(), request);
    }

    @PostMapping("/me/password")
    @Operation(summary = "Change my password",
            description = "Checks the current password, then replaces it in Keycloak. The passwords are never logged or stored here.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password changed"),
            @ApiResponse(responseCode = "400", description = "Wrong current password, or new password outside the policy", content = @Content),
            @ApiResponse(responseCode = "503", description = "Keycloak unreachable or not configured", content = @Content)
    })
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        keycloakAuthService.changePassword(
                currentUserProvider.keycloakId(),
                currentUserProvider.requireCurrentUser().getEmail(),
                request.currentPassword(),
                request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List all profiles (ADMIN)",
            description = "Returns every SplitPay profile (active and closed). Admin only.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All profiles"),
            @ApiResponse(responseCode = "403", description = "Caller is not an ADMIN", content = @Content)
    })
    public List<UserResponse> listAll() {
        return userService.listAll();
    }

    @PostMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a user profile (ADMIN)",
            description = "Creates a SplitPay profile for an email-based development identity. Login credentials remain managed by the identity provider.")
    public ResponseEntity<UserResponse> createAsAdmin(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.createAsAdmin(request);
        return ResponseEntity.created(URI.create("/api/users/" + created.id())).body(created);
    }

    @PutMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a user profile (ADMIN)",
            description = "Updates profile name and phone. Email and login identity are managed separately.")
    public UserResponse updateAsAdmin(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request) {
        return userService.updateAsAdmin(id, request);
    }

    @PatchMapping("/admin/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Close or reactivate a user profile (ADMIN)",
            description = "Closing is a soft delete. A user with a non-zero wallet balance cannot be closed.")
    public UserResponse setStatusAsAdmin(
            @PathVariable UUID id,
            @Valid @RequestBody AdminUserStatusRequest request) {
        return userService.setStatusAsAdmin(id, request.status());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get a profile by id (ADMIN)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile found"),
            @ApiResponse(responseCode = "403", description = "Caller is not an ADMIN", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content)
    })
    public UserResponse byId(
            @Parameter(description = "User id", examples = @ExampleObject(value = "11111111-1111-1111-1111-111111111111"))
            @PathVariable UUID id) {
        return userService.findById(id);
    }

    @GetMapping("/{id}/kyc-status")
    @Tag(name = "Internal")
    @Operation(summary = "KYC status of a user (internal)",
            description = "Internal contract used by the other services to gate money operations. Not meant to be exposed by the gateway.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Current KYC status"),
            @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content)
    })
    public KycStatusResponse kycStatus(
            @Parameter(examples = @ExampleObject(value = "11111111-1111-1111-1111-111111111111"))
            @PathVariable UUID id) {
        return userService.kycStatusOf(id);
    }

    @GetMapping("/{id}/contact")
    @Tag(name = "Internal")
    @Operation(summary = "Contact details of a user (internal)",
            description = "Internal contract used by notification-service. Not meant to be exposed by the gateway.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Contact details"),
            @ApiResponse(responseCode = "404", description = "Unknown user", content = @Content)
    })
    public UserContactResponse contact(
            @Parameter(examples = @ExampleObject(value = "11111111-1111-1111-1111-111111111111"))
            @PathVariable UUID id) {
        return userService.contactOf(id);
    }

    @DeleteMapping("/me")
    @Operation(summary = "Close my profile",
            description = "Soft delete. Refused with 409 when the wallet is not empty, and with 503 when the balance cannot be checked.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Profile closed"),
            @ApiResponse(responseCode = "409", description = "Wallet is not empty", content = @Content),
            @ApiResponse(responseCode = "503", description = "Wallet service unreachable", content = @Content)
    })
    public ResponseEntity<Void> closeMe() {
        userService.closeCurrentUser(currentUserProvider.requireCurrentUser());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
