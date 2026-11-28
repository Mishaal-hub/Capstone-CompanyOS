package com.companyos.backend;

import com.companyos.backend.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtUtilTests {

    private static final String OLD_DEFAULT = "default-companyos-dev-jwt-secret-key-32-chars-minimum!";

    private JwtUtil createAndInit(String secret) {
        JwtUtil util = new JwtUtil();
        ReflectionTestUtils.setField(util, "secretString", secret);
        ReflectionTestUtils.invokeMethod(util, "initKey");
        return util;
    }

    @Test
    void missingSecretThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> createAndInit(null));
    }

    @Test
    void blankSecretThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> createAndInit("   \t\n  "));
    }

    @Test
    void shortSecret31CharsThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> createAndInit("a".repeat(31)));
    }

    @Test
    void oldPublicDefaultSecretThrowsIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> createAndInit(OLD_DEFAULT));
    }

    @Test
    void valid32PlusCharSecretGeneratesAndValidatesToken() {
        JwtUtil util = createAndInit("  my-strong-test-jwt-secret-key-32-chars-min  ");
        String token = util.generateToken(42L, "alice@test.invalid", "ADMIN", 7L);

        assertTrue(util.isTokenValid(token));
        assertEquals("alice@test.invalid", util.extractUsername(token));
        assertEquals(42L, util.extractUserId(token));
        assertEquals("ADMIN", util.extractRole(token));
        assertEquals(7L, util.extractOrganizationId(token));
    }
}
