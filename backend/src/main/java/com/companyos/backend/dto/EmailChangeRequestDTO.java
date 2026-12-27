package com.companyos.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * EmailChangeRequestDTO — request payload for POST /api/users/email-change.
 */
public class EmailChangeRequestDTO {

    @NotBlank(message = "New email is required")
    @Email(message = "New email must be a valid email address")
    private String newEmail;

    @NotBlank(message = "Current password is required")
    private String currentPassword;

    public EmailChangeRequestDTO() {}

    public String getNewEmail() { return newEmail; }
    public void setNewEmail(String newEmail) { this.newEmail = newEmail != null ? newEmail.trim() : null; }

    public String getCurrentPassword() { return currentPassword; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }
}
