package com.asesorhub.service.user;

import com.asesorhub.exception.TooManyLoginAttemptsException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptServiceTest {

    private MutableClock clock;
    private LoginAttemptService loginAttemptService;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"));
        loginAttemptService = new LoginAttemptService(clock, 5, Duration.ofMinutes(15));
    }

    @Test
    void allowsFourFailedAttemptsAndLocksOnFifth() {
        for (int i = 1; i <= 4; i++) {
            assertDoesNotThrow(() -> loginAttemptService.checkNotBlocked("user@example.com", "10.0.0.1"));
            assertTrue(loginAttemptService.recordFailedAttempt("user@example.com", "10.0.0.1").isEmpty());
        }

        var fifthAttempt = loginAttemptService.recordFailedAttempt("user@example.com", "10.0.0.1");
        assertTrue(fifthAttempt.isPresent());
        assertEquals(900L, fifthAttempt.get().getRetryAfterSeconds());

        TooManyLoginAttemptsException blocked = assertThrows(
                TooManyLoginAttemptsException.class,
                () -> loginAttemptService.checkNotBlocked("user@example.com", "10.0.0.1")
        );
        assertEquals(900L, blocked.getRetryAfterSeconds());
    }

    @Test
    void blocksByIpEvenWithDifferentUsernamesAndUnlocksAfterFifteenMinutes() {
        for (int i = 1; i <= 4; i++) {
            assertTrue(loginAttemptService.recordFailedAttempt("unknown" + i + "@example.com", "203.0.113.5").isEmpty());
        }
        assertTrue(loginAttemptService.recordFailedAttempt("unknown5@example.com", "203.0.113.5").isPresent());

        // Still blocked after 10 minutes without resetting the timer
        clock.advance(Duration.ofMinutes(10));
        TooManyLoginAttemptsException stillBlocked = assertThrows(
                TooManyLoginAttemptsException.class,
                () -> loginAttemptService.checkNotBlocked("another@example.com", "203.0.113.5")
        );
        assertEquals(300L, stillBlocked.getRetryAfterSeconds());

        // Unlocks once 15 minutes have passed
        clock.advance(Duration.ofMinutes(5));
        assertDoesNotThrow(() -> loginAttemptService.checkNotBlocked("another@example.com", "203.0.113.5"));
    }

    @Test
    void resetsAttemptsAfterSuccessfulLogin() {
        for (int i = 1; i <= 4; i++) {
            assertTrue(loginAttemptService.recordFailedAttempt("User@Example.com", "10.0.0.2").isEmpty());
        }

        loginAttemptService.resetAttempts("user@example.com", "10.0.0.2");

        for (int i = 1; i <= 4; i++) {
            assertTrue(loginAttemptService.recordFailedAttempt("user@example.com", "10.0.0.2").isEmpty());
        }
    }

    @Test
    void extractsFirstIpFromXForwardedForHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "198.51.100.10, 10.0.0.1");
        request.setRemoteAddr("127.0.0.1");

        assertEquals("198.51.100.10", loginAttemptService.extractClientIp(request));
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneId.of("UTC");
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
