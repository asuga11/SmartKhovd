package com.backend.service;

import com.backend.dto.AuthDtos.LoginReq;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.AuthTokenRepository;
import com.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AuthTransactionTest {
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired AuthTokenRepository tokens;
    @Autowired PasswordEncoder encoder;

    private User createUser() {
        return users.save(User.builder().username("test-" + UUID.randomUUID())
                .passwordHash(encoder.encode("correct-password")).role(Role.MEMBER).build());
    }

    @Test
    void failedLoginCommitsAttemptCounterAndLocksAccount() {
        User user = createUser();
        for (int i = 0; i < 5; i++) {
            assertEquals(401, assertThrows(ApiException.class, () -> auth.login(
                    new LoginReq(user.getUsername(), "wrong-password"), "127.0.0.1", "test")).getStatus());
        }
        User saved = users.findById(user.getId()).orElseThrow();
        assertEquals(5, saved.getFailedAttempts());
        assertNotNull(saved.getLockedUntil());
        assertEquals(423, assertThrows(ApiException.class, () -> auth.login(
                new LoginReq(user.getUsername(), "correct-password"), "127.0.0.1", "test")).getStatus());
        assertEquals(saved.getLockedUntil(), users.findById(user.getId()).orElseThrow().getLockedUntil());
        assertEquals(6, tokens.findAll().stream().filter(t -> user.getId().equals(t.getUserId())
                && "LOGIN_ATTEMPT".equals(t.getTokenType().name())).count());
    }

    @Test
    void expiredLockAllowsCorrectPasswordAndClearsFailureCounter() {
        User user = createUser();
        user.setFailedAttempts(5);
        user.setLockedUntil(LocalDateTime.now().minusMinutes(1));
        users.save(user);
        var result = auth.login(new LoginReq(user.getUsername(), "correct-password"), "127.0.0.1", "test");
        assertNotNull(result.getAccessToken());
        User saved = users.findById(user.getId()).orElseThrow();
        assertEquals(0, saved.getFailedAttempts());
        assertNull(saved.getLockedUntil());
    }

    @Test
    void concurrentFailedLoginsCannotLoseAttempts() throws Exception {
        User user = createUser();
        var ready = new java.util.concurrent.CountDownLatch(5);
        var start = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(5)) {
            var attempts = new java.util.ArrayList<java.util.concurrent.Future<Integer>>();
            for (int i = 0; i < 5; i++) attempts.add(pool.submit(() -> {
                ready.countDown();
                if (!start.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("Login start timed out");
                return assertThrows(ApiException.class, () -> auth.login(
                        new LoginReq(user.getUsername(), "wrong-password"), "127.0.0.1", "concurrent-test")).getStatus();
            }));
            try { assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS)); }
            finally { start.countDown(); }
            for (var attempt : attempts) assertEquals(401, attempt.get(10, java.util.concurrent.TimeUnit.SECONDS));
        }
        User saved = users.findById(user.getId()).orElseThrow();
        assertEquals(5, saved.getFailedAttempts());
        assertNotNull(saved.getLockedUntil());
        assertEquals(423, assertThrows(ApiException.class, () -> auth.login(
                new LoginReq(user.getUsername(), "correct-password"), "127.0.0.1", "test")).getStatus());
    }

    @Test
    void expiredLockStartsANewAttemptWindowForIncorrectPassword() {
        User user = createUser();
        user.setFailedAttempts(5);
        user.setLockedUntil(LocalDateTime.now().minusMinutes(1));
        users.save(user);
        assertEquals(401, assertThrows(ApiException.class, () -> auth.login(
                new LoginReq(user.getUsername(), "wrong-password"), "127.0.0.1", "test")).getStatus());
        User saved = users.findById(user.getId()).orElseThrow();
        assertEquals(1, saved.getFailedAttempts());
        assertNull(saved.getLockedUntil());
    }

    @Test
    void reusingRefreshTokenCommitsRevocationOfReplacementTokens() {
        User user = createUser();
        var original = auth.login(new LoginReq(user.getUsername(), "correct-password"), "127.0.0.1", "test");
        var replacement = auth.refresh(original.getRefreshToken(), "127.0.0.1", "test");
        assertEquals(401, assertThrows(ApiException.class,
                () -> auth.refresh(original.getRefreshToken(), "127.0.0.1", "test")).getStatus());
        assertTrue(tokens.findAll().stream().filter(t -> user.getId().equals(t.getUserId()))
                .allMatch(t -> t.getRevokedAt() != null));
        assertEquals(401, assertThrows(ApiException.class,
                () -> auth.refresh(replacement.getRefreshToken(), "127.0.0.1", "test")).getStatus());
    }
}
