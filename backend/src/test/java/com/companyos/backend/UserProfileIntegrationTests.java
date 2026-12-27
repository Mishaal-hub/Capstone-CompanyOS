package com.companyos.backend;

import com.companyos.backend.entity.User;
import com.companyos.backend.repository.AuditLogRepository;
import com.companyos.backend.repository.UserRepository;
import com.companyos.backend.util.JwtUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:user_profile_test;DB_CLOSE_DELAY=-1;MODE=MySQL;NON_KEYWORDS=VALUE",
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
    "jwt.secret=user-profile-test-signing-key-not-for-production-at-least-32-chars"
})
class UserProfileIntegrationTests {

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    AuditLogRepository audits;

    @Autowired
    JwtUtil jwt;

    private final HttpClient http = HttpClient.newHttpClient();
    private User userA;
    private User userB;
    private String tokenA;
    private String tokenB;

    @BeforeEach
    void setup() {
        audits.deleteAll();
        users.deleteAll();
        userA = createUser("alice@test.invalid", "Alice Initial", 101L);
        userB = createUser("bob@test.invalid", "Bob Initial", 101L);
        tokenA = jwt.generateToken(userA.getUserId(), userA.getUsername(), "MEMBER", 101L);
        tokenB = jwt.generateToken(userB.getUserId(), userB.getUsername(), "MEMBER", 101L);
    }

    private User createUser(String email, String fullName, Long orgId) {
        User u = new User();
        u.setUsername(email);
        u.setFullName(fullName);
        u.setPassword("$2a$10$dummyhashedpasswordvalue123456789012345678901234567890");
        u.setVerificationCode("123456");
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

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        assertEquals(401, call("GET", "/api/users/profile", null, null).statusCode());
        assertEquals(401, call("PUT", "/api/users/profile", null, "{\"fullName\":\"X\"}").statusCode());
        assertEquals(401, call("PUT", "/api/users/notification-preferences", null, "{\"taskReminders\":false}").statusCode());
    }

    @Test
    void profileReadAndUpdateRoundTripTrimsNameAuditsAndNeverExposesSecrets() throws Exception {
        var getResp = call("GET", "/api/users/profile", tokenA, null);
        assertEquals(200, getResp.statusCode(), getResp.body());
        assertTrue(getResp.body().contains("\"email\":\"alice@test.invalid\""));
        assertTrue(getResp.body().contains("\"fullName\":\"Alice Initial\""));
        assertTrue(getResp.body().contains("\"taskReminders\":true"));
        assertFalse(getResp.body().contains("password"));
        assertFalse(getResp.body().contains("verificationCode"));
        assertFalse(getResp.body().contains("123456"));

        var putResp = call("PUT", "/api/users/profile", tokenA, "{\"fullName\":\"  Alice Updated  \"}");
        assertEquals(200, putResp.statusCode(), putResp.body());
        assertTrue(putResp.body().contains("\"fullName\":\"Alice Updated\""));

        User reloaded = users.findById(userA.getUserId()).orElseThrow();
        assertEquals("Alice Updated", reloaded.getFullName());
        assertEquals(1, audits.count());
    }

    @Test
    void blankOrTooLongFullNameReturns400() throws Exception {
        assertEquals(400, call("PUT", "/api/users/profile", tokenA, "{\"fullName\":\"   \"}").statusCode());
        assertEquals(400, call("PUT", "/api/users/profile", tokenA, "{\"fullName\":\"\"}").statusCode());
        assertEquals(400, call("PUT", "/api/users/profile", tokenA, "{\"fullName\":\"" + "a".repeat(101) + "\"}").statusCode());
    }

    @Test
    void notificationPreferencesRoundTripAndUserIsolation() throws Exception {
        String prefsBody = """
            {"userId":%d,"taskReminders":false,"projectUpdates":true,"mateInsights":false,"weeklyDigest":false}
            """.formatted(userB.getUserId());

        var putResp = call("PUT", "/api/users/notification-preferences", tokenA, prefsBody);
        assertEquals(200, putResp.statusCode(), putResp.body());
        assertTrue(putResp.body().contains("\"taskReminders\":false"));
        assertTrue(putResp.body().contains("\"projectUpdates\":true"));
        assertTrue(putResp.body().contains("\"mateInsights\":false"));
        assertTrue(putResp.body().contains("\"weeklyDigest\":false"));

        // User A updated
        User reloadedA = users.findById(userA.getUserId()).orElseThrow();
        assertFalse(reloadedA.getNotifyTaskReminders());
        assertTrue(reloadedA.getNotifyProjectUpdates());
        assertFalse(reloadedA.getNotifyMateInsights());
        assertFalse(reloadedA.getNotifyWeeklyDigest());

        // User B untouched despite spoofed userId
        User reloadedB = users.findById(userB.getUserId()).orElseThrow();
        assertTrue(reloadedB.getNotifyTaskReminders());
        assertTrue(reloadedB.getNotifyMateInsights());
        assertTrue(reloadedB.getNotifyWeeklyDigest());

        // User A cannot affect User B's name either
        call("PUT", "/api/users/profile", tokenA,
                "{\"userId\":" + userB.getUserId() + ",\"fullName\":\"Hacked Name\"}");
        assertEquals("Bob Initial", users.findById(userB.getUserId()).orElseThrow().getFullName());
        assertEquals(2, audits.count());
    }
}
