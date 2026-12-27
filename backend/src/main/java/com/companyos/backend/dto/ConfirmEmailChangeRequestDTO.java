package com.companyos.backend.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * ConfirmEmailChangeRequestDTO — request payload for POST /api/auth/confirm-email-change.
 */
public class ConfirmEmailChangeRequestDTO {

    @NotBlank(message = "Token is required")
    private String token;

    public ConfirmEmailChangeRequestDTO() {}

    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}
