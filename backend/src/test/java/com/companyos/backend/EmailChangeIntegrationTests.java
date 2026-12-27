package com.companyos.backend;

import com.companyos.backend.entity.EmailChangeRequest;
import com.companyos.backend.entity.User;
import com.companyos.backend.repository.AuditLogRepository;
import com.companyos.backend.repository.EmailChangeRequestRepository;
import com.companyos.backend.repository.UserRepository;
import com.companyos.backend.service.EmailService;
import com.companyos.backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:email_change_test;DB_CLOSE_DELAY=-1;MODE=MySQL;NON_KEYWORDS=VALUE",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "spring.jpa.show-sql=false",
    "spring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true",
    "spring.mail.host=localhost",
    "spring.mail.username=test",
    "spring.mail.password=test",
    "jwt.secret=email-change-test-signing-key-not-for-production-32-chars",
    "app.base-url=http://localhost:5173"
})
class EmailChangeIntegrationTests {

    @LocalServerPort
    int port;

    @MockitoBean
    EmailService emailService;

    @Autowired
    UserRepository users;

    @Autowired
    EmailChangeRequestRepository emailChangeRequests;

    @Autowired
    AuditLogRepository audits;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtUtil jwt;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private final HttpClient http = HttpClient.newHttpClient();
    private User localUser;
    private User otherUser;
    private User googleUser;
    private String localToken;
    private String googleToken;

    @BeforeEach
    void setup() {
        audits.deleteAll();
        emailChangeRequests.deleteAll();
        users.deleteAll();

        localUser = saveUser("old@test.invalid", "Pass@123", "LOCAL", 101L);
        otherUser = saveUser("taken@test.invalid", "Pass@123", "LOCAL", 101L);
        googleUser = saveUser("google@test.invalid", null, "GOOGLE", 101L);

        localToken = jwt.generateToken(localUser.getUserId(), localUser.getUsername(), "MEMBER", 101L);
        googleToken = jwt.generateToken(googleUser.getUserId(), googleUser.getUsername(), "MEMBER", 101L);
    }

    private User saveUser(String email, String rawPass, String provider, Long orgId) {
        User u = new User();
        u.setUsername(email);
        u.setFullName("Test User");
        u.setPassword(rawPass != null ? passwordEncoder.encode(rawPass) : null);
        u.setAuthProvider(provider);
        u.setRole("MEMBER");
        u.setOrganizationId(orgId);
        u.setVerified(true);
        return users.saveAndFlush(u);
    }

    private HttpResponse<String> call(String method, String path, String token, String body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String extractRawToken(String link) {
        int idx = link.indexOf("token=");
        assertTrue(idx > 0, "Expected token= in link: " + link);
        return link.substring(idx + "token=".length());
    }

    @Test
    void validationAndGuardChecksForEmailChangeRequest() throws Exception {
        // Google account blocked -> 403
        assertEquals(403, call("POST", "/api/users/email-change", googleToken,
                "{\"newEmail\":\"g2@test.invalid\",\"currentPassword\":\"Pass@123\"}").statusCode());

        // Wrong password -> 400
        assertEquals(400, call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"new@test.invalid\",\"currentPassword\":\"Wrong@123\"}").statusCode());

        // Same email -> 400
        assertEquals(400, call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"OLD@test.invalid\",\"currentPassword\":\"Pass@123\"}").statusCode());

        // Duplicate email -> 400
        assertEquals(400, call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"taken@test.invalid\",\"currentPassword\":\"Pass@123\"}").statusCode());
    }

    @Test
    void cooldownAndReplacedTokenBehavior() throws Exception {
        var first = call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"first@test.invalid\",\"currentPassword\":\"Pass@123\"}");
        assertEquals(200, first.statusCode(), first.body());

        ArgumentCaptor<String> linkCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendEmailChangeLink(eq("first@test.invalid"), linkCaptor.capture());
        String firstRawToken = extractRawToken(linkCaptor.getValue());

        // Immediate second request hits 60s cooldown -> 403
        assertEquals(403, call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"second@test.invalid\",\"currentPassword\":\"Pass@123\"}").statusCode());

        // Backdate createdAt to bypass cooldown for replacement test
        EmailChangeRequest firstReq = emailChangeRequests.findAll().getFirst();
        jdbcTemplate.update(
                "UPDATE email_change_requests SET created_at = ? WHERE id = ?",
                Timestamp.from(Instant.now().minusSeconds(65)),
                firstReq.getId()
        );

        // Second request invalidates first token
        var second = call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"second@test.invalid\",\"currentPassword\":\"Pass@123\"}");
        assertEquals(200, second.statusCode(), second.body());

        // First token is now rejected
        assertEquals(400, call("POST", "/api/auth/confirm-email-change", null,
                "{\"token\":\"" + firstRawToken + "\"}").statusCode());
    }

    @Test
    void expiredAndUsedTwiceTokensAreRejectedAndSuccessUpdatesUsernameAuditsAndInvalidatesOldJwt() throws Exception {
        // Request email change (with mixed case & whitespace to test normalisation)
        var reqResp = call("POST", "/api/users/email-change", localToken,
                "{\"newEmail\":\"  NewUser@Test.Invalid \",\"currentPassword\":\"Pass@123\"}");
        assertEquals(200, reqResp.statusCode(), reqResp.body());

        ArgumentCaptor<String> linkCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendEmailChangeLink(eq("newuser@test.invalid"), linkCaptor.capture());
        String rawToken = extractRawToken(linkCaptor.getValue());

        // Stored hash must NOT equal raw token
        EmailChangeRequest saved = emailChangeRequests.findAll().getFirst();
        assertNotEquals(rawToken, saved.getTokenHash());
        assertEquals(64, saved.getTokenHash().length());

        // GET /profile shows pendingEmail
        var profileResp = call("GET", "/api/users/profile", localToken, null);
        assertEquals(200, profileResp.statusCode(), profileResp.body());
        assertTrue(profileResp.body().contains("\"pendingEmail\":\"newuser@test.invalid\""), profileResp.body());

        // Test expired token rejection
        saved.setExpiresAt(Instant.now().minusSeconds(5));
        emailChangeRequests.saveAndFlush(saved);
        assertEquals(400, call("POST", "/api/auth/confirm-email-change", null,
                "{\"token\":\"" + rawToken + "\"}").statusCode());

        // Restore valid expiry and confirm
        saved.setExpiresAt(Instant.now().plusSeconds(1800));
        emailChangeRequests.saveAndFlush(saved);

        var confirmResp = call("POST", "/api/auth/confirm-email-change", null,
                "{\"token\":\"" + rawToken + "\"}");
        assertEquals(200, confirmResp.statusCode(), confirmResp.body());
        assertFalse(confirmResp.body().contains("eyJ")); // No JWT issued

        // Security notice sent to OLD address
        verify(emailService).sendEmailChangedNotice("old@test.invalid", "newuser@test.invalid");

        // Audit row written directly
        assertEquals(1, audits.count());

        // Username updated
        User updated = users.findById(localUser.getUserId()).orElseThrow();
        assertEquals("newuser@test.invalid", updated.getUsername());

        // Using the same token twice -> 400
        assertEquals(400, call("POST", "/api/auth/confirm-email-change", null,
                "{\"token\":\"" + rawToken + "\"}").statusCode());

        // Old token now returns 401 (Task 1)
        assertEquals(401, call("GET", "/api/users/profile", localToken, null).statusCode());

        // Old email can no longer log in
        assertNotEquals(200, call("POST", "/api/auth/login", null,
                "{\"username\":\"old@test.invalid\",\"password\":\"Pass@123\"}").statusCode());

        // New email can log in
        var newLogin = call("POST", "/api/auth/login", null,
                "{\"username\":\"newuser@test.invalid\",\"password\":\"Pass@123\"}");
        assertEquals(200, newLogin.statusCode(), newLogin.body());
        assertTrue(newLogin.body().contains("token"));
    }
}
