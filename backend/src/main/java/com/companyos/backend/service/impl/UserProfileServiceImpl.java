package com.companyos.backend.service.impl;

import com.companyos.backend.dto.ChangePasswordRequestDTO;
import com.companyos.backend.dto.EmailChangeRequestDTO;
import com.companyos.backend.dto.NotificationPreferencesDTO;
import com.companyos.backend.dto.ProfileResponseDTO;
import com.companyos.backend.dto.UpdateProfileRequestDTO;
import com.companyos.backend.entity.AuditLog;
import com.companyos.backend.entity.EmailChangeRequest;
import com.companyos.backend.entity.User;
import com.companyos.backend.repository.AuditLogRepository;
import com.companyos.backend.repository.EmailChangeRequestRepository;
import com.companyos.backend.repository.UserRepository;
import com.companyos.backend.service.AuditService;
import com.companyos.backend.service.EmailService;
import com.companyos.backend.service.UserProfileService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
public class UserProfileServiceImpl implements UserProfileService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final long COOLDOWN_SECONDS = 60L;
    private static final long TOKEN_TTL_MINUTES = 30L;

    private final UserRepository userRepository;
    private final AuditService auditService;
    private final AuditLogRepository auditLogRepository;
    private final EmailChangeRequestRepository emailChangeRequestRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final String appBaseUrl;

    public UserProfileServiceImpl(UserRepository userRepository,
                                  AuditService auditService,
                                  AuditLogRepository auditLogRepository,
                                  EmailChangeRequestRepository emailChangeRequestRepository,
                                  EmailService emailService,
                                  PasswordEncoder passwordEncoder,
                                  @Value("${app.base-url:http://localhost:5173}") String appBaseUrl) {
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.auditLogRepository = auditLogRepository;
        this.emailChangeRequestRepository = emailChangeRequestRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.appBaseUrl = appBaseUrl;
    }

    @Override
    @Transactional(readOnly = true)
    public ProfileResponseDTO getProfile(String username) {
        User user = resolveUser(username);
        return toProfileDTO(user);
    }

    @Override
    @Transactional
    public ProfileResponseDTO updateProfile(String username, UpdateProfileRequestDTO request) {
        User user = resolveUser(username);
        user.setFullName(request.getFullName().trim());
        userRepository.save(user);
        auditService.log("UPDATE", "USER", user.getUserId(), "Updated profile fullName");
        return toProfileDTO(user);
    }

    @Override
    @Transactional
    public NotificationPreferencesDTO updateNotificationPreferences(String username, NotificationPreferencesDTO request) {
        User user = resolveUser(username);
        if (request.getTaskReminders() != null) {
            user.setNotifyTaskReminders(request.getTaskReminders());
        }
        if (request.getProjectUpdates() != null) {
            user.setNotifyProjectUpdates(request.getProjectUpdates());
        }
        if (request.getMateInsights() != null) {
            user.setNotifyMateInsights(request.getMateInsights());
        }
        if (request.getWeeklyDigest() != null) {
            user.setNotifyWeeklyDigest(request.getWeeklyDigest());
        }
        userRepository.save(user);
        auditService.log("UPDATE", "USER", user.getUserId(), "Updated notification preferences");
        return toPrefsDTO(user);
    }

    @Override
    @Transactional
    public void changePassword(String username, ChangePasswordRequestDTO request) {
        User user = resolveUser(username);
        if (user.getPassword() == null) {
            throw new IllegalStateException("This account uses Google sign-in and does not have a password to change.");
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must differ from your current password.");
        }
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);
        auditService.log("UPDATE", "USER", user.getUserId(), "Changed password");
    }

    @Override
    @Transactional
    public void requestEmailChange(String username, EmailChangeRequestDTO request) {
        User user = resolveUser(username);
        if (user.getPassword() == null) {
            throw new IllegalStateException("This account uses Google sign-in and cannot change its email address.");
        }
        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }

        String normalizedNewEmail = request.getNewEmail().trim().toLowerCase();
        if (normalizedNewEmail.equalsIgnoreCase(user.getUsername())) {
            throw new IllegalArgumentException("New email must differ from your current email.");
        }
        if (userRepository.existsByUsername(normalizedNewEmail)) {
            throw new IllegalArgumentException("An account with this email already exists.");
        }

        Instant now = Instant.now();
        emailChangeRequestRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getUserId())
                .filter(prev -> prev.getCreatedAt() != null && prev.getCreatedAt().isAfter(now.minusSeconds(COOLDOWN_SECONDS)))
                .ifPresent(prev -> {
                    throw new IllegalStateException("Please wait 60 seconds before requesting another email change.");
                });

        List<EmailChangeRequest> pending = emailChangeRequestRepository.findByUserIdAndUsedFalse(user.getUserId());
        for (EmailChangeRequest oldReq : pending) {
            oldReq.setUsed(true);
        }
        if (!pending.isEmpty()) {
            emailChangeRequestRepository.saveAll(pending);
        }

        byte[] randomBytes = new byte[32];
        SECURE_RANDOM.nextBytes(randomBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);

        EmailChangeRequest changeReq = new EmailChangeRequest();
        changeReq.setUserId(user.getUserId());
        changeReq.setNewEmail(normalizedNewEmail);
        changeReq.setTokenHash(sha256Hex(rawToken));
        changeReq.setExpiresAt(now.plus(TOKEN_TTL_MINUTES, ChronoUnit.MINUTES));
        changeReq.setUsed(false);
        emailChangeRequestRepository.save(changeReq);

        String base = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl;
        String link = base + "/confirm-email-change?token=" + rawToken;
        emailService.sendEmailChangeLink(normalizedNewEmail, link);
    }

    @Override
    @Transactional
    public void confirmEmailChange(String token) {
        String tokenHash = sha256Hex(token);
        EmailChangeRequest req = emailChangeRequestRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired email change link."));

        if (req.isUsed()) {
            throw new IllegalArgumentException("This email change link has already been used.");
        }
        if (req.getExpiresAt().isBefore(Instant.now())) {
            throw new IllegalArgumentException("This email change link has expired.");
        }
        if (userRepository.existsByUsername(req.getNewEmail())) {
            throw new IllegalArgumentException("This email address is already in use.");
        }

        User user = userRepository.findById(req.getUserId())
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        String oldEmail = user.getUsername();
        user.setUsername(req.getNewEmail());
        userRepository.save(user);

        req.setUsed(true);
        emailChangeRequestRepository.save(req);

        auditLogRepository.save(new AuditLog(
                user.getOrganizationId(),
                user.getUserId(),
                req.getNewEmail(),
                "UPDATE",
                "USER",
                user.getUserId(),
                "Confirmed email change from " + oldEmail + " to " + req.getNewEmail()
        ));

        emailService.sendEmailChangedNotice(oldEmail, req.getNewEmail());
    }

    private User resolveUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
    }

    private ProfileResponseDTO toProfileDTO(User user) {
        ProfileResponseDTO dto = new ProfileResponseDTO();
        dto.setFullName(user.getFullName());
        dto.setEmail(user.getUsername());
        dto.setRole(user.getRole());
        dto.setAuthProvider(user.getAuthProvider());
        dto.setAvatarUrl(user.getAvatarUrl());
        dto.setNotificationPreferences(toPrefsDTO(user));
        String pendingEmail = emailChangeRequestRepository
                .findFirstByUserIdAndUsedFalseAndExpiresAtAfterOrderByCreatedAtDesc(user.getUserId(), Instant.now())
                .map(EmailChangeRequest::getNewEmail)
                .orElse(null);
        dto.setPendingEmail(pendingEmail);
        return dto;
    }

    private NotificationPreferencesDTO toPrefsDTO(User user) {
        return new NotificationPreferencesDTO(
                user.getNotifyTaskReminders(),
                user.getNotifyProjectUpdates(),
                user.getNotifyMateInsights(),
                user.getNotifyWeeklyDigest()
        );
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
