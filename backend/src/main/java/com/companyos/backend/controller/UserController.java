package com.companyos.backend.controller;

import com.companyos.backend.dto.ChangePasswordRequestDTO;
import com.companyos.backend.dto.EmailChangeRequestDTO;
import com.companyos.backend.dto.NotificationPreferencesDTO;
import com.companyos.backend.dto.ProfileResponseDTO;
import com.companyos.backend.dto.UpdateProfileRequestDTO;
import com.companyos.backend.dto.UserProfileDTO;
import com.companyos.backend.entity.Organization;
import com.companyos.backend.entity.User;
import com.companyos.backend.repository.OrganizationRepository;
import com.companyos.backend.repository.UserRepository;
import com.companyos.backend.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

/**
 * UserController — endpoints for the logged-in user's own profile.
 *
 * GET  /api/users/me  — read profile (name, email, role, org)
 * PATCH /api/users/me — update full name and/or password
 *
 * Users can only read and update their own data.
 * Role, email (username), organizationId are read-only — these cannot be changed here.
 */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository      userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder     passwordEncoder;
    private final UserProfileService  userProfileService;

    public UserController(UserRepository userRepository,
                          OrganizationRepository organizationRepository,
                          PasswordEncoder passwordEncoder,
                          UserProfileService userProfileService) {
        this.userRepository       = userRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder      = passwordEncoder;
        this.userProfileService   = userProfileService;
    }

    // ── GET /api/users/profile ────────────────────────────────────────────────

    @GetMapping("/profile")
    public ResponseEntity<ProfileResponseDTO> getProfile(Authentication authentication) {
        return ResponseEntity.ok(userProfileService.getProfile(authentication.getName()));
    }

    // ── PUT /api/users/profile ────────────────────────────────────────────────

    @PutMapping("/profile")
    public ResponseEntity<ProfileResponseDTO> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequestDTO request) {
        return ResponseEntity.ok(userProfileService.updateProfile(authentication.getName(), request));
    }

    // ── PUT /api/users/notification-preferences ───────────────────────────────

    @PutMapping("/notification-preferences")
    public ResponseEntity<NotificationPreferencesDTO> updateNotificationPreferences(
            Authentication authentication,
            @RequestBody NotificationPreferencesDTO request) {
        return ResponseEntity.ok(
                userProfileService.updateNotificationPreferences(authentication.getName(), request));
    }

    // ── PUT /api/users/password ───────────────────────────────────────────────

    @PutMapping("/password")
    public ResponseEntity<Void> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequestDTO request) {
        userProfileService.changePassword(authentication.getName(), request);
        return ResponseEntity.ok().build();
    }

    // ── POST /api/users/email-change ──────────────────────────────────────────

    @PostMapping("/email-change")
    public ResponseEntity<java.util.Map<String, String>> requestEmailChange(
            Authentication authentication,
            @Valid @RequestBody EmailChangeRequestDTO request) {
        userProfileService.requestEmailChange(authentication.getName(), request);
        return ResponseEntity.ok(java.util.Map.of(
                "message", "Confirmation link sent to " + request.getNewEmail().trim().toLowerCase()
        ));
    }

    // ── GET /api/users/me ─────────────────────────────────────────────────────

    @GetMapping("/me")
    public ResponseEntity<UserProfileDTO> getMyProfile() {
        User user = currentUser();
        return ResponseEntity.ok(buildDTO(user));
    }

    // ── PATCH /api/users/me ───────────────────────────────────────────────────

    @PatchMapping("/me")
    public ResponseEntity<UserProfileDTO> updateMyProfile(@RequestBody UserProfileDTO request) {
        User user = currentUser();

        // Update full name if provided
        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            user.setFullName(request.getFullName().trim());
        }

        // Password change — only if both currentPassword and newPassword are supplied
        if (request.getNewPassword() != null && !request.getNewPassword().isBlank()) {
            // Must supply current password to prove identity
            if (request.getCurrentPassword() == null || request.getCurrentPassword().isBlank()) {
                throw new IllegalArgumentException("Current password is required to set a new password.");
            }
            // Google-only accounts have no password — reject password change
            if (user.getPassword() == null) {
                throw new IllegalArgumentException(
                        "This account uses Google sign-in and does not have a password to change.");
            }
            if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
                throw new IllegalArgumentException("Current password is incorrect.");
            }
            if (request.getNewPassword().length() < 8) {
                throw new IllegalArgumentException("New password must be at least 8 characters.");
            }
            user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        }

        userRepository.save(user);
        return ResponseEntity.ok(buildDTO(user));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private User currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) {
            throw new IllegalStateException("No authenticated user found.");
        }
        return userRepository.findByUsername(auth.getName())
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
    }

    private UserProfileDTO buildDTO(User user) {
        UserProfileDTO dto = new UserProfileDTO();
        dto.setUserId(user.getUserId());
        dto.setEmail(user.getUsername());
        dto.setFullName(user.getFullName());
        dto.setRole(user.getRole());
        dto.setOrganizationId(user.getOrganizationId());
        dto.setAuthProvider(user.getAuthProvider());
        dto.setAvatarUrl(user.getAvatarUrl());
        // currentPassword and newPassword are never returned
        if (user.getOrganizationId() != null) {
            organizationRepository.findById(user.getOrganizationId())
                    .ifPresent(org -> dto.setOrganizationName(org.getName()));
        }
        return dto;
    }
}
