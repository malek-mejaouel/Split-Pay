package tn.esprit.splitpay.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.user.auth.KeycloakAuthService;
import tn.esprit.splitpay.user.dto.LoginRequest;
import tn.esprit.splitpay.user.dto.RefreshTokenRequest;
import tn.esprit.splitpay.user.dto.RegisterRequest;
import tn.esprit.splitpay.user.dto.TokenResponse;

/**
 * Backend-mediated authentication. The SplitPay front-end keeps its own
 * email/password screens and posts here; this service exchanges the credentials
 * with the {@code splitpay} Keycloak realm and returns the realm's signed
 * tokens. The browser is never redirected to a Keycloak-hosted page and never
 * holds the confidential client secret.
 */
@RestController
@RequestMapping(value = "/api/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Authentication", description = "SplitPay login backed by the Keycloak realm")
public class AuthController {

    private final KeycloakAuthService keycloakAuthService;

    public AuthController(KeycloakAuthService keycloakAuthService) {
        this.keycloakAuthService = keycloakAuthService;
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in",
            description = "Validates email/password against Keycloak (Direct Access Grant) and returns the signed tokens. "
                    + "The password is never logged or stored.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authenticated, tokens returned"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content),
            @ApiResponse(responseCode = "401", description = "Invalid email or password", content = @Content),
            @ApiResponse(responseCode = "503", description = "Keycloak unreachable or not configured", content = @Content)
    })
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return keycloakAuthService.login(request.email(), request.password());
    }

    @PostMapping("/register")
    @Operation(summary = "Create an account",
            description = "Provisions the user in Keycloak through the Admin REST API, then opens a session so the "
                    + "browser stays on SplitPay pages. No hosted registration redirect.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Account created and authenticated"),
            @ApiResponse(responseCode = "400", description = "Invalid payload or realm password policy", content = @Content),
            @ApiResponse(responseCode = "409", description = "Email already registered", content = @Content),
            @ApiResponse(responseCode = "503", description = "Keycloak unreachable or not configured", content = @Content)
    })
    public TokenResponse register(@Valid @RequestBody RegisterRequest request) {
        keycloakAuthService.provisionUser(
                request.email(), request.password(), request.firstName(), request.lastName());
        return keycloakAuthService.login(request.email(), request.password());
    }

    @PostMapping("/refresh")
    @Operation(summary = "Refresh the session",
            description = "Rotates the access token using the refresh token. Returns an opaque error when the session expired.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "New tokens issued"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content),
            @ApiResponse(responseCode = "401", description = "Refresh token invalid or expired", content = @Content),
            @ApiResponse(responseCode = "503", description = "Keycloak unreachable or not configured", content = @Content)
    })
    public TokenResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return keycloakAuthService.refresh(request.refreshToken());
    }

    @PostMapping("/logout")
    @Operation(summary = "Sign out",
            description = "Revokes the refresh token at Keycloak. Always returns 204, even if the token was already invalid.")
    @ApiResponse(responseCode = "204", description = "Session revoked")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        keycloakAuthService.logout(request.refreshToken());
        return ResponseEntity.noContent().build();
    }
}
