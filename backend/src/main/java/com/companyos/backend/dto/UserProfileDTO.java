package com.companyos.backend.dto;

/**
 * UserProfileDTO — used by GET /api/users/me (read) and PATCH /api/users/me (update).
 *
 * Returned by GET: all fields populated from the User entity.
 * Sent on PATCH: only fullName and currentPassword/newPassword are accepted.
 *                organizationId, role, email, userId are always read-only — never updated.
 */
public class UserProfileDTO {

    // Read-only fields (returned on GET, ignored on PATCH)
    private Long   userId;
    private String email;
    private String role;
    private Long   organizationId;
    private String organizationName;
    private String authProvider;
    private String avatarUrl;

    // Updateable on PATCH
    private String fullName;

    // Password change fields — only used on PATCH, never returned on GET
    private String currentPassword;
    private String newPassword;

    public UserProfileDTO() {}

    // ── Getters & setters ──────────────────────────────────────────────────

    public Long   getUserId()                            { return userId; }
    public void   setUserId(Long v)                      { this.userId = v; }

    public String getEmail()                             { return email; }
    public void   setEmail(String v)                     { this.email = v; }

    public String getRole()                              { return role; }
    public void   setRole(String v)                      { this.role = v; }

    public Long   getOrganizationId()                    { return organizationId; }
    public void   setOrganizationId(Long v)              { this.organizationId = v; }

    public String getOrganizationName()                  { return organizationName; }
    public void   setOrganizationName(String v)          { this.organizationName = v; }

    public String getAuthProvider()                      { return authProvider; }
    public void   setAuthProvider(String v)              { this.authProvider = v; }

    public String getAvatarUrl()                         { return avatarUrl; }
    public void   setAvatarUrl(String v)                 { this.avatarUrl = v; }

    public String getFullName()                          { return fullName; }
    public void   setFullName(String v)                  { this.fullName = v; }

    public String getCurrentPassword()                   { return currentPassword; }
    public void   setCurrentPassword(String v)           { this.currentPassword = v; }

    public String getNewPassword()                       { return newPassword; }
    public void   setNewPassword(String v)               { this.newPassword = v; }
}
