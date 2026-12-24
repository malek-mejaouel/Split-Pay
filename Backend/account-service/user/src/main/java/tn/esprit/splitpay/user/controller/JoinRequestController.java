package tn.esprit.splitpay.user.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.user.dto.DiscoverableGroupResponse;
import tn.esprit.splitpay.user.dto.GroupMemberResponse;
import tn.esprit.splitpay.user.dto.JoinRequestResponse;
import tn.esprit.splitpay.user.security.CurrentUserProvider;
import tn.esprit.splitpay.user.service.JoinRequestService;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(value = "/api/groups", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Join requests", description = "Ask to join a household, approve or decline")
public class JoinRequestController {

    private final JoinRequestService joinRequestService;
    private final CurrentUserProvider currentUserProvider;

    public JoinRequestController(JoinRequestService joinRequestService, CurrentUserProvider currentUserProvider) {
        this.joinRequestService = joinRequestService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/discover")
    @Operation(summary = "Groups I can ask to join",
            description = "Every group I am not a member of. Only the name is exposed.")
    public List<DiscoverableGroupResponse> discover() {
        return joinRequestService.discover(currentUserProvider.requireCurrentUserId());
    }

    @GetMapping("/join-requests")
    @Operation(summary = "Join requests waiting for me", description = "Pending requests of the groups I own.")
    public List<JoinRequestResponse> toReview() {
        return joinRequestService.toReview(currentUserProvider.requireCurrentUserId());
    }

    @PostMapping("/{id}/join-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ask to join a group",
            description = "Gives no access until the owner approves. 409 if already a member or already requested.")
    public void request(@PathVariable UUID id) {
        joinRequestService.request(id, currentUserProvider.requireCurrentUserId());
    }

    @PostMapping("/{id}/join-requests/{userId}/approve")
    @Operation(summary = "Approve a join request",
            description = "Owner only. Publishes group.member-added. 404 if nothing is pending.")
    public GroupMemberResponse approve(@PathVariable UUID id, @PathVariable UUID userId) {
        return joinRequestService.approve(id, currentUserProvider.requireCurrentUserId(), userId);
    }

    @DeleteMapping("/{id}/join-requests/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Decline or withdraw a join request",
            description = "The owner declines a request, a user withdraws their own. 404 if nothing is pending.")
    public void remove(@PathVariable UUID id, @PathVariable UUID userId) {
        joinRequestService.remove(id, currentUserProvider.requireCurrentUserId(), userId);
    }
}
