# Settings Profile API — Design Spec (B009 / BE004 / FE003)

Date: 2026-11-25 | Mode: collaborative | Status: DRAFT — awaiting approval

## 1. Goal
Make the Settings page real. Today "Save Changes" is a no-op. Deliver a profile API
(name, password, email change, notification preferences) and wire Settings.jsx to it.

## 2. Decisions (from brainstorming)
| # | Decision | Choice |
|---|----------|--------|
| D1 | Scope | Name, change password, email change, notification preferences |
| D2 | Email-change verification | Confirmation LINK emailed to the NEW address (not OTP) |
| D3 | Token storage | DB table `email_change_requests` (hashed token) |
| D4 | Notification preferences | Store AND enforce in NotificationServiceImpl |
| D5 | APPROVAL_REQUIRED | Always delivered, no toggle |

## 3. Endpoints (all under /api, JWT required unless noted)
| Method | Path | Body | Result |
|--------|------|------|--------|
| GET | /users/profile | — | fullName, email, role, authProvider, avatarUrl, notificationPrefs, pendingEmail (nullable) |
| PUT | /users/profile | fullName | updated profile DTO |
| PUT | /users/password | currentPassword, newPassword | 200 message |
| PUT | /users/notification-preferences | taskReminders, projectUpdates, mateInsights, weeklyDigest | saved prefs |
| POST | /users/email-change | newEmail, currentPassword | 200 "link sent to new address" |
| POST | /auth/confirm-email-change (PUBLIC) | token | 200 message; user must log in again |

User id ALWAYS comes from the JWT/security context, never from the request body.
Responses never contain password, verificationCode or token hashes.

## 4. Email change rules
- Requires currentPassword. LOCAL accounts only: if authProvider contains GOOGLE -> 400/403 (email is tied to Google).
- newEmail: valid format, normalised (trim, lowercase), must differ from current, must not exist (`existsByUsername`).
- Token: 32 bytes SecureRandom, URL-safe base64. Only the SHA-256 hash is stored. Raw token only in the email link.
- Expiry 30 min, single use. A new request invalidates the user's previous pending request.
- Cooldown: max 1 request per 60 s per user.
- On confirm: re-check uniqueness (race), update `User.username`, mark request used, write audit log,
  send a security notice to the OLD address. The public endpoint does NOT issue a JWT; frontend sends user to login.
- Link target: `<frontend-base-url>/confirm-email-change?token=...` (new frontend route calls the public endpoint).
- Public endpoint must be added to SecurityConfig permitAll (already covered by /api/auth/**; verify).

## 5. Password change rules
- LOCAL accounts only (password non-null). Google-only accounts -> 400 with clear message.
- Verify currentPassword with BCrypt; new password must pass the same strength rule as registration and differ from the old one.
- Audit log entry. (Revoking existing JWTs is out of scope — tokens are stateless, 7-day expiry.)

## 6. Notification preferences
- 4 boolean fields on `User`, default TRUE. Existing rows must not break under ddl-auto=update
  (use nullable wrapper or `columnDefinition = "boolean default true"`; treat null as true).
- Enforcement inside `NotificationServiceImpl.sendNotification` (skip save when the matching toggle is off):

| Toggle | Types |
|--------|-------|
| taskReminders | TASK_ASSIGNED, DEADLINE_RISK |
| projectUpdates | PROJECT_UPDATE |
| mateInsights | MATE_RECOMMENDATION |
| weeklyDigest | none (email feature, AF004/AF005) — stored, not enforced yet |
| (no toggle) | APPROVAL_REQUIRED and any unknown type -> always delivered |

- Note: sendNotification currently has NO callers, so enforcement is verified by tests only until
  task-assignment / deadline / MATE code starts sending notifications.

## 7. Backend components
Entity `EmailChangeRequest`; repository; `UserProfileService(+Impl)`; `UserController`;
DTOs (UpdateProfileRequest, ChangePasswordRequest, EmailChangeRequestDTO, ConfirmEmailChangeRequest,
NotificationPrefsDTO, ProfileResponseDTO); `EmailService.sendEmailChangeLink / sendEmailChangedNotice`.

## 8. Frontend
- api.js: getProfile, updateProfile, changePassword, updateNotificationPrefs, requestEmailChange, confirmEmailChange.
- Settings.jsx: controlled inputs; real save with success/error; email-change form with "pending change" banner;
  Change Password dialog; toggles wired to API; Google accounts see email/password sections disabled with explanation.
- New route `/confirm-email-change` (public) in App.jsx: reads token, calls API, shows result, links to login.

## 9. Test plan (TDD, backend integration tests)
- Profile: get/update name; blank/too-long name rejected; unauthenticated -> 401; never leaks password.
- Password: wrong current -> 400; weak/same password -> 400; success then login with new password; Google-only -> 400.
- Email change: wrong password; duplicate email; same email; Google account blocked; cooldown;
  token expired / used / invalid / replaced; success updates username and old email can no longer log in;
  race on uniqueness at confirm.
- Prefs: defaults true; save/load round-trip; sendNotification skips when toggle off, delivers when on,
  APPROVAL_REQUIRED always delivered, unknown type delivered.
- Isolation: user A cannot read/modify user B (id from JWT only).

## 10. Out of scope
Avatar upload, JWT revocation/refresh, weekly-digest email sending, 2FA, S005/S006 hardening, org-level settings (BE005).

## 11. Open items to verify during planning
- How JwtAuthFilter resolves the user (subject = username?) so tokens issued before an email change behave safely.
- Frontend base URL config for the confirmation link (new env var, e.g. APP_BASE_URL).
- Existing password-strength validator location (reuse, don't duplicate).
