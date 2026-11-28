package com.companyos.backend.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class OtpServiceTests {

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant initial) {
            this.instant = initial;
            this.zone = ZoneId.of("UTC");
        }

        void advance(Duration d) {
            this.instant = this.instant.plus(d);
        }

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }

    @Test
    void validCodeVerifiesOnceAndNullSubmittedThrowsIllegalArgument() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-27T00:00:00Z"));
        OtpService service = new OtpService(clock);

        String code = service.generateOtp("User@Example.com");
        assertTrue(service.hasPendingOtp("user@example.com"));

        assertThrows(IllegalArgumentException.class, () -> service.verifyOtp("user@example.com", null));

        service.verifyOtp("user@example.com", " " + code + " ");
        assertFalse(service.hasPendingOtp("user@example.com"));
        assertThrows(IllegalArgumentException.class, () -> service.verifyOtp("user@example.com", code));
    }

    @Test
    void fiveWrongAttemptsLockEvenTheCorrectCode() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-27T00:00:00Z"));
        OtpService service = new OtpService(clock);

        String code = service.generateOtp("lock@example.com");
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 5; i++) {
            assertThrows(IllegalArgumentException.class, () -> service.verifyOtp("lock@example.com", wrong));
        }

        assertThrows(IllegalStateException.class, () -> service.verifyOtp("lock@example.com", code));
    }

    @Test
    void expiredCodeThrowsIllegalStateAndIsPurged() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-27T00:00:00Z"));
        OtpService service = new OtpService(clock);

        String code = service.generateOtp("exp@example.com");
        clock.advance(Duration.ofMinutes(11));

        assertThrows(IllegalStateException.class, () -> service.verifyOtp("exp@example.com", code));
        assertFalse(service.hasPendingOtp("exp@example.com"));
    }
                                                                                                            
    @Test
    void resendEnforces60sCooldownAndReplacesPreviousCodeAfterCooldown() {
        MutableClock clock = new MutableClock(Instant.parse("2026-11-27T00:00:00Z"));
        OtpService service = new OtpService(clock);

        String initial = service.generateOtp("resend@example.com");
        String firstResend = service.generateResendOtp("resend@example.com");

        // Within 60s -> IllegalStateException
        clock.advance(Duration.ofSeconds(30));
        assertThrows(IllegalStateException.class, () -> service.generateResendOtp("resend@example.com"));

        // After 60s -> new working code
        clock.advance(Duration.ofSeconds(31));
        String secondResend = service.generateResendOtp("resend@example.com");

        if (!initial.equals(secondResend)) {
            assertThrows(IllegalArgumentException.class, () -> service.verifyOtp("resend@example.com", initial));
        }
        if (!firstResend.equals(secondResend)) {
            assertThrows(IllegalArgumentException.class, () -> service.verifyOtp("resend@example.com", firstResend));
        }
        service.verifyOtp("resend@example.com", secondResend);
    }
}
