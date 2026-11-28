package com.companyos.backend.dto;

/**
 * Shared password policy constants used by registration and password-change DTOs.
 */
public final class PasswordPolicy {

    private PasswordPolicy() {}

    public static final String STRONG_PASSWORD_REGEX =
            "^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@$!%*?&#^()_+\\-=\\[\\]{};':\"\\\\|,.<>\\/?]).{8,}$";

    public static final String STRONG_PASSWORD_MESSAGE =
            "Password must contain at least one uppercase letter, one lowercase letter, one digit, and one special character";
}
