package com.companyos.backend;

import com.companyos.backend.entity.User;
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

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:jwt_filter_test;DB_CLOSE_DELAY=-1;MODE=MySQL;NON_KEYWORDS=VALUE",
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
    "jwt.secret=jwt-filter-test-signing-key-not-for-production-at-least-32-chars"
})
class JwtAuthFilterIntegrationTests {

    @LocalServerPort
    int port;

    @Autowired
    UserRepository users;

    @Autowired
    JwtUtil jwt;

    private final HttpClient http = HttpClient.newHttpClient();
    private static final String PROTECTED_URL = "/api/calendar/events?from=2026-10-01T00:00:00Z&to=2026-11-01T00:00:00Z";

    @BeforeEach
    void setup() {
        users.deleteAll();
    }

    private User saveUser(String username, Long orgId) {
        User u = new User();
        u.setUsername(username);
        u.setOrganizationId(orgId);
        u.setRole("MEMBER");
        u.setVerified(true);
        return users.saveAndFlush(u);
    }

    private HttpResponse<String> getProtected(String token) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + PROTECTED_URL))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void normalTokenSucceedsAndStaleTokenAfterEmailChangeIsRejectedEvenIfOldEmailReRegistered() throws Exception {
        User userA = saveUser("a@x.com", 101L);
        String oldTokenA = jwt.generateToken(userA.getUserId(), userA.getUsername(), "MEMBER", 101L);

        // Normal token works
        assertEquals(200, getProtected(oldTokenA).statusCode());

        // User A's username is changed in DB to b@x.com
        userA.setUsername("b@x.com");
        users.saveAndFlush(userA);

        // Old token must now be rejected with 401
        assertEquals(401, getProtected(oldTokenA).statusCode());

        // New user registers with a@x.com
        User newUser = saveUser("a@x.com", 202L);
        String newToken = jwt.generateToken(newUser.getUserId(), newUser.getUsername(), "MEMBER", 202L);

        // Old token for A must STILL be rejected (cannot impersonate newUser)
        assertEquals(401, getProtected(oldTokenA).statusCode());
        // New user's own token works
        assertEquals(200, getProtected(newToken).statusCode());
    }
}
