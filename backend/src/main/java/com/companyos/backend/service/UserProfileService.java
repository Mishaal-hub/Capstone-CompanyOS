package com.companyos.backend.service;

import com.companyos.backend.dto.ChangePasswordRequestDTO;
import com.companyos.backend.dto.EmailChangeRequestDTO;
import com.companyos.backend.dto.NotificationPreferencesDTO;
import com.companyos.backend.dto.ProfileResponseDTO;
import com.companyos.backend.dto.UpdateProfileRequestDTO;

public interface UserProfileService {

    ProfileResponseDTO getProfile(String username);

    ProfileResponseDTO updateProfile(String username, UpdateProfileRequestDTO request);

    NotificationPreferencesDTO updateNotificationPreferences(String username, NotificationPreferencesDTO request);

    void changePassword(String username, ChangePasswordRequestDTO request);

    void requestEmailChange(String username, EmailChangeRequestDTO request);

    void confirmEmailChange(String token);
}
