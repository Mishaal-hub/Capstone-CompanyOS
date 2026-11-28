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
import org.springframework.security.crypto.password.PasswordEncoder;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:change_password_test;DB_CLOSE_DELAY=-1;MODE=MySQL;NON_KEYWORDS=VALUE",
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
    "jwt.secret=change-password-test-signing-key-not-for-production-32-chars"
})
class ChangePasswordIntegrationTests {

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    AuditLogRepository audits;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    JwtUtil jwt;

    private final HttpClient http = HttpClient.newHttpClient();
    private User localUser;
    private User googleUser;
    private String localToken;
    private String googleToken;

    @BeforeEach
    void setup() {
        audits.deleteAll();
        users.deleteAll();

        User l = new User();
        l.setUsername("local@test.invalid");
        l.setFullName("Local User");
        l.setPassword(passwordEncoder.encode("OldPass@123"));
        l.setAuthProvider("LOCAL");
        l.setRole("MEMBER");
        l.setOrganizationId(101L);
        l.setVerified(true);
        localUser = users.saveAndFlush(l);
        localToken = jwt.generateToken(localUser.getUserId(), localUser.getUsername(), "MEMBER", 101L);

        User g = new User();
        g.setUsername("google@test.invalid");
        g.setFullName("Google User");
        g.setPassword(null);
        g.setAuthProvider("GOOGLE");
        g.setGoogleId("google-sub-123");
        g.setRole("MEMBER");
        g.setOrganizationId(101L);
        g.setVerified(true);
        googleUser = users.saveAndFlush(g);
        googleToken = jwt.generateToken(googleUser.getUserId(), googleUser.getUsername(), "MEMBER", 101L);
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
    void unauthenticatedReturns401AndGoogleAccountReturns403() throws Exception {
        assertEquals(401, call("PUT", "/api/users/password", null,
                "{\"currentPassword\":\"OldPass@123\",\"newPassword\":\"NewPass@123\"}").statusCode());

        var googleResp = call("PUT", "/api/users/password", googleToken,
                "{\"currentPassword\":\"OldPass@123\",\"newPassword\":\"NewPass@123\"}");
        assertEquals(403, googleResp.statusCode(), googleResp.body());
    }

    @Test
    void wrongCurrentPasswordWeakNewPasswordAndSamePasswordReturn400() throws Exception {
        // Wrong current password
        assertEquals(400, call("PUT", "/api/users/password", localToken,
                "{\"currentPassword\":\"WrongPass@1\",\"newPassword\":\"NewPass@123\"}").statusCode());

        // Weak new password
        assertEquals(400, call("PUT", "/api/users/password", localToken,
                "{\"currentPassword\":\"OldPass@123\",\"newPassword\":\"weak\"}").statusCode());

        // Same as old password
        assertEquals(400, call("PUT", "/api/users/password", localToken,
                "{\"currentPassword\":\"OldPass@123\",\"newPassword\":\"OldPass@123\"}").statusCode());
    }

    @Test
    void successfulChangeAuditsAndOldPasswordCanNoLongerLogInWhileNewOneCan() throws Exception {
        var resp = call("PUT", "/api/users/password", localToken,
                "{\"currentPassword\":\"OldPass@123\",\"newPassword\":\"NewPass@123\"}");
        assertEquals(200, resp.statusCode(), resp.body());
        assertEquals(1, audits.count());

        // Old password cannot log in
        var oldLogin = call("POST", "/api/auth/login", null,
                "{\"username\":\"local@test.invalid\",\"password\":\"OldPass@123\"}");
        assertNotEquals(200, oldLogin.statusCode());

        // New password can log in
        var newLogin = call("POST", "/api/auth/login", null,
                "{\"username\":\"local@test.invalid\",\"password\":\"NewPass@123\"}");
        assertEquals(200, newLogin.statusCode(), newLogin.body());
        assertTrue(newLogin.body().contains("token"));
    }
}
