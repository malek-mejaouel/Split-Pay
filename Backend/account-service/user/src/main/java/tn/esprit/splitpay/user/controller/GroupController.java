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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.esprit.splitpay.user.dto.AddGroupMemberRequest;
import tn.esprit.splitpay.user.dto.CreateGroupRequest;
import tn.esprit.splitpay.user.dto.GroupMemberResponse;
import tn.esprit.splitpay.user.dto.GroupResponse;
import tn.esprit.splitpay.user.dto.UpdateGroupRequest;
import tn.esprit.splitpay.user.security.CurrentUserProvider;
import tn.esprit.splitpay.user.service.GroupService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping(value = "/api/groups", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Groups", description = "Shared households and their membership")
public class GroupController {

    private final GroupService groupService;
    private final CurrentUserProvider currentUserProvider;

    public GroupController(GroupService groupService, CurrentUserProvider currentUserProvider) {
        this.groupService = groupService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @Operation(summary = "Create a group",
            description = "The creator automatically becomes the OWNER member.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Group created"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content)
    })
    public ResponseEntity<GroupResponse> create(@Valid @RequestBody CreateGroupRequest request) {
        GroupResponse created = groupService.create(currentUserProvider.requireCurrentUserId(), request);
        return ResponseEntity.created(URI.create("/api/groups/" + created.id())).body(created);
    }

    @GetMapping
    @Operation(summary = "My groups", description = "Groups where I am an active member, newest first.")
    @ApiResponse(responseCode = "200", description = "My groups")
    public List<GroupResponse> mine() {
        return groupService.listMine(currentUserProvider.requireCurrentUserId());
    }

    @GetMapping("/{id}")
    @Operation(summary = "One of my groups")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Group found"),
            @ApiResponse(responseCode = "403", description = "Caller is not a member", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown group", content = @Content)
    })
    public GroupResponse byId(
            @Parameter(examples = @ExampleObject(value = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
            @PathVariable UUID id) {
        return groupService.get(id, currentUserProvider.requireCurrentUserId());
    }

    @PutMapping("/{id}")
    @Operation(summary = "Rename my group", description = "Owner only.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Group updated"),
            @ApiResponse(responseCode = "400", description = "Invalid payload", content = @Content),
            @ApiResponse(responseCode = "403", description = "Caller is not the owner", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown group", content = @Content)
    })
    public GroupResponse update(
            @Parameter(examples = @ExampleObject(value = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
            @PathVariable UUID id,
            @Valid @RequestBody UpdateGroupRequest request) {
        return groupService.update(id, currentUserProvider.requireCurrentUserId(), request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete my group", description = "Owner only. Memberships are deleted with it.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Group deleted"),
            @ApiResponse(responseCode = "403", description = "Caller is not the owner", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown group", content = @Content)
    })
    public ResponseEntity<Void> delete(
            @Parameter(examples = @ExampleObject(value = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
            @PathVariable UUID id) {
        groupService.delete(id, currentUserProvider.requireCurrentUserId());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @GetMapping("/{id}/members")
    @Operation(summary = "Members of my group", description = "Active members only, oldest first.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Active members"),
            @ApiResponse(responseCode = "403", description = "Caller is not a member", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown group", content = @Content)
    })
    public List<GroupMemberResponse> members(
            @Parameter(examples = @ExampleObject(value = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
            @PathVariable UUID id) {
        return groupService.members(id, currentUserProvider.requireCurrentUserId());
    }

    @PostMapping("/{id}/members")
    @Operation(summary = "Add a member", description = "Owner only. Publishes group.member-added.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Member added"),
            @ApiResponse(responseCode = "403", description = "Caller is not the owner", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown group or unknown user", content = @Content),
            @ApiResponse(responseCode = "409", description = "Already an active member", content = @Content)
    })
    public ResponseEntity<GroupMemberResponse> addMember(
            @Parameter(examples = @ExampleObject(value = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
            @PathVariable UUID id,
            @Valid @RequestBody AddGroupMemberRequest request) {
        GroupMemberResponse created = groupService.addMember(
                id, currentUserProvider.requireCurrentUserId(), request);
        return ResponseEntity.created(URI.create("/api/groups/" + id + "/members/" + created.userId()))
                .body(created);
    }

    @DeleteMapping("/{id}/members/{userId}")
    @Operation(summary = "Remove a member or leave",
            description = "The owner may remove anybody, a member may remove himself. The owner cannot leave his own group (409).")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Membership ended"),
            @ApiResponse(responseCode = "403", description = "Caller is neither the owner nor the member himself", content = @Content),
            @ApiResponse(responseCode = "404", description = "Unknown group or membership", content = @Content),
            @ApiResponse(responseCode = "409", description = "The owner tried to leave", content = @Content)
    })
    public ResponseEntity<Void> removeMember(
            @Parameter(examples = @ExampleObject(value = "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa"))
            @PathVariable UUID id,
            @Parameter(description = "User whose membership ends",
                    examples = @ExampleObject(value = "22222222-2222-2222-2222-222222222222"))
            @PathVariable UUID userId) {
        groupService.removeMember(id, currentUserProvider.requireCurrentUserId(), userId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }

    @GetMapping("/admin")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List all groups (ADMIN)")
    public List<GroupResponse> listAll() {
        return groupService.listAll();
    }

    @GetMapping("/admin/{id}/members")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List active members of any group (ADMIN)")
    public List<GroupMemberResponse> adminMembers(@PathVariable UUID id) {
        return groupService.membersAsAdmin(id);
    }

    @PutMapping("/admin/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a group (ADMIN)")
    public GroupResponse adminUpdate(@PathVariable UUID id,
                                     @Valid @RequestBody UpdateGroupRequest request) {
        return groupService.updateAsAdmin(id, request);
    }

    @PostMapping("/admin/{id}/members")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Add a member to any group (ADMIN)")
    public ResponseEntity<GroupMemberResponse> adminAddMember(
            @PathVariable UUID id,
            @Valid @RequestBody AddGroupMemberRequest request) {
        GroupMemberResponse created = groupService.addMemberAsAdmin(
                id, currentUserProvider.requireCurrentUserId(), request);
        return ResponseEntity.created(URI.create("/api/groups/" + id + "/members/" + created.userId()))
                .body(created);
    }

    @DeleteMapping("/admin/{id}/members/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Remove a member from any group (ADMIN)")
    public ResponseEntity<Void> adminRemoveMember(@PathVariable UUID id, @PathVariable UUID userId) {
        groupService.removeMemberAsAdmin(id, userId);
        return ResponseEntity.noContent().build();
    }
}
