package com.platform.api.web.controller;

import com.platform.api.application.user.dto.UserDtos;
import com.platform.api.application.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Admin - Users", description = "Admin-only user management")
public class AdminController {

    private final UserService userService;

    @GetMapping
    @Operation(summary = "List all users (paginated)")
    public Page<UserDtos.UserResponse> listUsers(@PageableDefault(size = 20) Pageable pageable) {
        return userService.findAll(pageable);
    }

    @PostMapping("/{userId}/roles")
    @Operation(summary = "Assign a role to a user")
    public UserDtos.UserResponse assignRole(
            @PathVariable Long userId,
            @Valid @RequestBody UserDtos.AssignRoleRequest request) {
        return userService.assignRole(userId, request);
    }

    @PatchMapping("/{userId}/toggle")
    @Operation(summary = "Enable or disable a user account")
    public ResponseEntity<Void> toggleUser(@PathVariable Long userId) {
        userService.toggleEnabled(userId);
        return ResponseEntity.noContent().build();
    }
}
