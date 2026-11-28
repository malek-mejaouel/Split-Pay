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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.user.dto.CreateKycRequest;
import tn.esprit.splitpay.user.dto.KycRequestResponse;
import tn.esprit.splitpay.user.dto.KycReviewRequest;
import tn.esprit.splitpay.user.entity.KycRequestStatus;
import tn.esprit.splitpay.user.security.CurrentUserProvider;
import tn.esprit.splitpay.user.service.KycService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(value = "/api/kyc", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "KYC", description = "Identity verification: submission by the user, review by an ADMIN")
public class KycController {

    private final KycService kycService;
    private final CurrentUserProvider currentUserProvider;

    public KycController(KycService kycService, CurrentUserProvider currentUserProvider) {
        this.kycService = kycService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @Operation(summary = "Submit my KYC",
            description = "Submits an identity document for review. The document number is never logged.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Submission registered as PENDING"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content),
            @ApiResponse(responseCode = "409", description = "A submission is already pending or already validated", content = @Content)
    })
    public ResponseEntity<KycRequestResponse> submit(@Valid @RequestBody CreateKycRequest request) {
        KycRequestResponse created = kycService.submit(currentUserProvider.requireCurrentUser(), request);
        return ResponseEntity
                .created(URI.create("/api/kyc/" + created.id()))
                .body(created);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List submissions to review (ADMIN)",
            description = "Defaults to the PENDING queue, oldest first.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Matching submissions"),
            @ApiResponse(responseCode = "403", description = "Caller is not an ADMIN", content = @Content)
    })
    public List<KycRequestResponse> list(
            @Parameter(description = "Status to filter on", examples = @ExampleObject(value = "PENDING"))
            @RequestParam(required = false) KycRequestStatus status) {
        return kycService.findForReview(status);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Validate or reject a submission (ADMIN)",
            description = "Publishes kyc.validated or kyc.rejected. rejectionReason is mandatory when rejecting.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Decision recorded"),
            @ApiResponse(responseCode = "400", description = "Invalid decision or missing rejection reason", content = @Content),
            @ApiResponse(responseCode = "403", description = "Caller is not an ADMIN", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown KYC request", content = @Content),
            @ApiResponse(responseCode = "409", description = "Already reviewed", content = @Content)
    })
    public KycRequestResponse review(
            @Parameter(examples = @ExampleObject(value = "55555555-5555-5555-5555-555555555555"))
            @PathVariable UUID id,
            @Valid @RequestBody KycReviewRequest request) {
        UUID reviewerId = currentUserProvider.requireCurrentUserId();
        return kycService.review(id, request, reviewerId);
    }
}
