package com.companyos.backend;

import com.companyos.backend.entity.User;
import com.companyos.backend.repository.OrganizationRepository;
import com.companyos.backend.repository.UserRepository;
import com.companyos.backend.service.EmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.datasource.url=jdbc:h2:mem:signup_verify_test;DB_CLOSE_DELAY=-1;MODE=MySQL;NON_KEYWORDS=VALUE",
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
    "jwt.secret=signup-verify-test-signing-key-not-for-production-32-chars"
})
class SignupVerificationIntegrationTests {

    @LocalServerPort
    int port;

    @MockitoBean
    EmailService emailService;

    @Autowired
    UserRepository users;

    @Autowired
    OrganizationRepository orgs;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void setup() {
        users.deleteAll();
        orgs.deleteAll();
    }

    private HttpResponse<String> postJson(String path, String json) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postForm(String path) throws Exception {
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return http.send(req, HttpResponse.BodyHandlers.ofString());
    }

    private String registerAndCaptureCode(String email) throws Exception {
        String body = """
            {"username":"%s","password":"Strong@123","fullName":"Signup User","organizationName":"Test Org"}
            """.formatted(email);
        var resp = postJson("/api/auth/register", body);
        assertEquals(201, resp.statusCode(), resp.body());

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailService).sendVerificationEmail(eq(email), codeCaptor.capture());
        return codeCaptor.getValue();
    }

    private String enc(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }

    @Test
    void correctCodeVerifiesAndDoesNotStoreCodeOnUserAndAlreadyVerifiedReturnsExistingMessage() throws Exception {
        String email = "verify-ok@test.invalid";
        String code = registerAndCaptureCode(email);

        User before = users.findByUsername(email).orElseThrow();
        assertNull(before.getVerificationCode(), "User.verificationCode should no longer be stored");

        var verifyResp = postForm("/api/auth/verify?username=" + enc(email) + "&code=" + enc(code));
        assertEquals(200, verifyResp.statusCode(), verifyResp.body());
        assertTrue(verifyResp.body().contains("Email verified successfully"));

        assertTrue(users.findByUsername(email).orElseThrow().isVerified());

        // Already verified returns existing message
        var again = postForm("/api/auth/verify?username=" + enc(email) + "&code=" + enc(code));
        assertEquals(200, again.statusCode(), again.body());
        assertTrue(again.body().contains("already verified"));
    }

    @Test
    void fiveWrongCodesLockTheCodeUntilResendAndResendInvalidatesOldCodeAndEnforcesCooldown() throws Exception {
        String email = "lockout@test.invalid";
        String initialCode = registerAndCaptureCode(email);
        String wrongCode = initialCode.equals("000000") ? "111111" : "000000";

        // 5 wrong attempts -> 400 each
        for (int i = 0; i < 5; i++) {
            var bad = postForm("/api/auth/verify?username=" + enc(email) + "&code=" + enc(wrongCode));
            assertEquals(400, bad.statusCode(), bad.body());
        }

        // 6th attempt even with the CORRECT code is locked -> 403
        var locked = postForm("/api/auth/verify?username=" + enc(email) + "&code=" + enc(initialCode));
        assertEquals(403, locked.statusCode(), locked.body());

        // Resend gives a new working code
        var resend1 = postForm("/api/auth/resend-verification?username=" + enc(email));
        assertEquals(200, resend1.statusCode(), resend1.body());

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(2)).sendVerificationEmail(eq(email), captor.capture());
        String newCode = captor.getAllValues().get(1);

        // Immediate second resend hits 60s cooldown -> 403
        var resend2 = postForm("/api/auth/resend-verification?username=" + enc(email));
        assertEquals(403, resend2.statusCode(), resend2.body());

        // Old code no longer works (if different), new code verifies
        if (!initialCode.equals(newCode)) {
            assertEquals(400, postForm("/api/auth/verify?username=" + enc(email) + "&code=" + enc(initialCode)).statusCode());
        }
        var ok = postForm("/api/auth/verify?username=" + enc(email) + "&code=" + enc(newCode));
        assertEquals(200, ok.statusCode(), ok.body());
    }
}
