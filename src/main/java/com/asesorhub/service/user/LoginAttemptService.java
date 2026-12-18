package com.asesorhub.service.user;

import com.asesorhub.exception.TooManyLoginAttemptsException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static com.asesorhub.utils.Constants.LOGIN_LOCKOUT_DURATION_MINUTES;
import static com.asesorhub.utils.Constants.MAX_LOGIN_ATTEMPTS;

@Service
public class LoginAttemptService {

    private static final int MAX_CACHE_ENTRIES = 10_000;

    private final Cache<String, AttemptState> attemptsCache;
    private final Clock clock;
    private final int maxAttempts;
    private final Duration lockoutDuration;

    public LoginAttemptService() {
        this(Clock.systemUTC(), MAX_LOGIN_ATTEMPTS, Duration.ofMinutes(LOGIN_LOCKOUT_DURATION_MINUTES));
    }

    LoginAttemptService(Clock clock, int maxAttempts, Duration lockoutDuration) {
        this.clock = clock;
        this.maxAttempts = maxAttempts;
        this.lockoutDuration = lockoutDuration;
        this.attemptsCache = Caffeine.newBuilder()
                .expireAfterWrite(Math.max(1L, lockoutDuration.toMinutes()), TimeUnit.MINUTES)
                .maximumSize(MAX_CACHE_ENTRIES)
                .build();
    }

    public void checkNotBlocked(String username, String clientIp) {
        Instant now = clock.instant();
        long maxRemainingSeconds = 0L;

        for (String key : buildKeys(username, clientIp)) {
            AttemptState state = attemptsCache.getIfPresent(key);
            if (state == null || state.lockedUntil() == null) {
                continue;
            }
            if (now.isBefore(state.lockedUntil())) {
                long remaining = Math.max(1L, Duration.between(now, state.lockedUntil()).toSeconds());
                maxRemainingSeconds = Math.max(maxRemainingSeconds, remaining);
            } else {
                attemptsCache.invalidate(key);
            }
        }

        if (maxRemainingSeconds > 0L) {
            throw buildLockoutException(maxRemainingSeconds);
        }
    }

    public Optional<TooManyLoginAttemptsException> recordFailedAttempt(String username, String clientIp) {
        Instant now = clock.instant();
        long maxRemainingSeconds = 0L;

        for (String key : buildKeys(username, clientIp)) {
            AttemptState updated = attemptsCache.asMap().compute(key, (k, existing) -> {
                if (existing == null) {
                    return nextState(1, now);
                }
                if (existing.lockedUntil() != null) {
                    if (now.isBefore(existing.lockedUntil())) {
                        return existing;
                    }
                    return nextState(1, now);
                }
                return nextState(existing.attempts() + 1, now);
            });

            if (updated != null && updated.lockedUntil() != null && now.isBefore(updated.lockedUntil())) {
                long remaining = Math.max(1L, Duration.between(now, updated.lockedUntil()).toSeconds());
                maxRemainingSeconds = Math.max(maxRemainingSeconds, remaining);
            }
        }

        if (maxRemainingSeconds > 0L) {
            return Optional.of(buildLockoutException(maxRemainingSeconds));
        }
        return Optional.empty();
    }

    public void resetAttempts(String username, String clientIp) {
        for (String key : buildKeys(username, clientIp)) {
            attemptsCache.invalidate(key);
        }
    }

    public String extractClientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private AttemptState nextState(int attemptCount, Instant now) {
        if (attemptCount >= maxAttempts) {
            return new AttemptState(attemptCount, now.plus(lockoutDuration));
        }
        return new AttemptState(attemptCount, null);
    }

    private List<String> buildKeys(String username, String clientIp) {
        List<String> keys = new ArrayList<>(2);
        if (username != null && !username.isBlank()) {
            keys.add("user:" + username.trim().toLowerCase(Locale.ROOT));
        }
        if (clientIp != null && !clientIp.isBlank()) {
            keys.add("ip:" + clientIp.trim());
        }
        return keys;
    }

    private TooManyLoginAttemptsException buildLockoutException(long retryAfterSeconds) {
        long retryAfterMinutes = Math.max(1L, (long) Math.ceil(retryAfterSeconds / 60.0));
        String message = String.format(
                "Too many failed login attempts. Please try again in %d minute(s).",
                retryAfterMinutes
        );
        return new TooManyLoginAttemptsException(message, retryAfterSeconds);
    }

    record AttemptState(int attempts, Instant lockedUntil) {
    }
}
