package com.platform.api.web.controller;

import com.platform.api.application.user.dto.UserDtos;
import com.platform.api.application.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Users", description = "User profile and password management")
public class UserController {

    private final UserService userService;

    @GetMapping("/me")
    @Operation(summary = "Get current authenticated user's profile")
    public UserDtos.UserResponse getCurrentUser(@AuthenticationPrincipal UserDetails userDetails) {
        return userService.findByEmail(userDetails.getUsername());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or #userDetails.username == @userRepository.findById(#id).map(u -> u.getEmail()).orElse('')")
    @Operation(summary = "Get user by ID (admin or self)")
    public UserDtos.UserResponse getById(@PathVariable Long id,
                                          @AuthenticationPrincipal UserDetails userDetails) {
        return userService.findById(id);
    }

    @PutMapping("/me")
    @Operation(summary = "Update current user's profile")
    public UserDtos.UserResponse updateProfile(
            @AuthenticationPrincipal UserDetails userDetails,
            @Valid @RequestBody UserDtos.UpdateProfileRequest request) {
        UserDtos.UserResponse current = userService.findByEmail(userDetails.getUsername());
        return userService.updateProfile(current.getId(), request);
    }

    @PatchMapping("/me/password")
    @Operation(summary = "Change current user's password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal UserDetails userDetails,
            @Valid @RequestBody UserDtos.ChangePasswordRequest request) {
        UserDtos.UserResponse current = userService.findByEmail(userDetails.getUsername());
        userService.changePassword(current.getId(), request);
        return ResponseEntity.noContent().build();
    }
}
