package com.companyos.backend.dto;

/**
 * ProfileResponseDTO — response payload for GET /api/users/profile and PUT /api/users/profile.
 * Never includes password, verificationCode, or token hashes.
 */
public class ProfileResponseDTO {

    private String fullName;
    private String email;
    private String role;
    private String authProvider;
    private String avatarUrl;
    private NotificationPreferencesDTO notificationPreferences;
    private String pendingEmail;

    public ProfileResponseDTO() {}

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public String getAuthProvider() { return authProvider; }
    public void setAuthProvider(String authProvider) { this.authProvider = authProvider; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public NotificationPreferencesDTO getNotificationPreferences() { return notificationPreferences; }
    public void setNotificationPreferences(NotificationPreferencesDTO notificationPreferences) {
        this.notificationPreferences = notificationPreferences;
    }

    public String getPendingEmail() { return pendingEmail; }
    public void setPendingEmail(String pendingEmail) { this.pendingEmail = pendingEmail; }
}
