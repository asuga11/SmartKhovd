package com.backend.service;

import com.backend.dto.AuthDtos.*;
import com.backend.entity.*;
import com.backend.enums.TokenType;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.*;
import com.backend.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final int MAX_USER_AGENT_LEN = 512;
    private static final int MAX_IP_LEN = 45;

    private final UserRepository userRepo;
    private final AuthTokenRepository tokenRepo;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final PushDeviceService pushDevices;

    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCK_MIN = 15;

    @Transactional(noRollbackFor = ApiException.class)
    public LoginRes login(LoginReq req, String ip, String ua) {
        // Serialize attempts for this account so concurrent failures cannot overwrite its lockout counter.
        User u = userRepo.findForLogin(req.getUsername()).orElse(null);
        if (u == null) {
            logAttempt(null, req.getUsername(), ip, ua, false, "USER_NOT_FOUND");
            throw new ApiException(401, "INVALID_CREDENTIALS");
        }

        if (!u.getIsActive()) throw new ApiException(403, "ACCOUNT_INACTIVE");

        if (u.getLockedUntil() != null && u.getLockedUntil().isAfter(LocalDateTime.now())) {
            logAttempt(u.getId(), u.getUsername(), ip, ua, false, "LOCKED");
            throw new ApiException(423, "ACCOUNT_LOCKED");
        }
        if (u.getLockedUntil() != null) {
            u.setFailedAttempts(0);
            u.setLockedUntil(null);
        }

        if (!encoder.matches(req.getPassword(), u.getPasswordHash())) {
            int fails = u.getFailedAttempts() + 1;
            u.setFailedAttempts(fails);
            if (fails >= MAX_ATTEMPTS) u.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MIN));
            userRepo.save(u);
            logAttempt(u.getId(), u.getUsername(), ip, ua, false, "BAD_PASSWORD");
            throw new ApiException(401, "INVALID_CREDENTIALS");
        }

        if (req.getArea() != null && ("ADMIN".equals(req.getArea()) != (u.getRole() == Role.ADMIN))) {
            throw new ApiException(403, "ADMIN".equals(req.getArea())
                    ? "Энэ хуудас зөвхөн платформын админд зориулагдсан." : "Админ нэвтрэх хуудсыг ашиглана уу.");
        }
        u.setLastLoginAt(LocalDateTime.now());
        u.setFailedAttempts(0);
        u.setLockedUntil(null);
        userRepo.save(u);
        logAttempt(u.getId(), u.getUsername(), ip, ua, true, null);

        return issueTokens(u, ip, ua);
    }

    @Transactional
    public LoginRes register(RegisterReq req, String ip, String ua) {
        com.backend.validation.PasswordPolicy.validate(req.getPassword(), 8);
        String email = req.getEmail().trim().toLowerCase(java.util.Locale.ROOT);
        if (userRepo.existsByUsername(email) || userRepo.existsByEmailIgnoreCase(email)) {
            throw new ApiException(409, "EMAIL_ALREADY_REGISTERED");
        }
        User user = User.builder()
                .username(email)
                .email(email)
                .fullName(req.getFullName().trim())
                .passwordHash(encoder.encode(req.getPassword()))
                .role(Role.MEMBER)
                .isActive(true)
                .build();
        user = userRepo.save(user);
        return issueTokens(user, ip, ua);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginRes refresh(String refreshToken, String ip, String ua) {
        try {
            if (!jwt.isValidRefresh(refreshToken)) {
                throw new ApiException(401, "REFRESH_INVALID");
            }
            var claims = jwt.parseRefresh(refreshToken);
            String jti = claims.get("jti", String.class);
            Long userId = Long.valueOf(claims.getSubject());

            AuthToken at = tokenRepo.findByJtiAndTokenHash(jti, sha256(refreshToken))
                    .orElseThrow(() -> new ApiException(401, "REFRESH_INVALID"));
            if (at.getRevokedAt() != null || at.getExpiresAt().isBefore(LocalDateTime.now())) {
                if (at.getUserId() != null) tokenRepo.revokeAllByUser(at.getUserId());
                throw new ApiException(401, "REFRESH_INVALID");
            }
            if (!TokenType.REFRESH.equals(at.getTokenType()) || !userId.equals(at.getUserId())) {
                throw new ApiException(401, "REFRESH_INVALID");
            }

            at.setRevokedAt(LocalDateTime.now());
            tokenRepo.save(at);

            User u = userRepo.findById(userId)
                    .orElseThrow(() -> new ApiException(401, "REFRESH_INVALID"));
            if (!Boolean.TRUE.equals(u.getIsActive())) {
                throw new ApiException(403, "ACCOUNT_INACTIVE");
            }

            return issueTokens(u, ip, ua);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(401, "REFRESH_INVALID");
        }
    }

    @Transactional
    public void logout(String jti) {
        tokenRepo.findByJti(jti).ifPresent(t -> {
            t.setRevokedAt(LocalDateTime.now());
            tokenRepo.save(t);
        });
    }

    @Transactional
    public void logoutAll(Long userId) {
        pushDevices.deactivateAll(userId);
        tokenRepo.revokeAllByUser(userId);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public LoginRes changePassword(Long userId, ChangePasswordReq req, String ip, String ua) {
        com.backend.validation.PasswordPolicy.validate(req.getNewPassword(), 8);
        User user = userRepo.findForPasswordChange(userId)
                .orElseThrow(() -> new ApiException(401, "UNAUTHORIZED"));
        if (!Boolean.TRUE.equals(user.getIsActive())) throw new ApiException(403, "ACCOUNT_INACTIVE");
        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(LocalDateTime.now()))
            throw new ApiException(423, "ACCOUNT_LOCKED");
        if (user.getLockedUntil() != null) {
            user.setFailedAttempts(0);
            user.setLockedUntil(null);
        }
        if (!encoder.matches(req.getCurrentPassword(), user.getPasswordHash())) {
            int attempts = user.getFailedAttempts() + 1;
            user.setFailedAttempts(attempts);
            if (attempts >= MAX_ATTEMPTS) user.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MIN));
            userRepo.save(user);
            throw new ApiException(400, "Одоогийн нууц үг буруу байна.");
        }
        user.setPasswordHash(encoder.encode(req.getNewPassword()));
        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        userRepo.save(user);
        tokenRepo.revokeAllByUser(userId);
        return issueTokens(user, ip, ua);
    }

    @Transactional(readOnly = true)
    public UserInfo me(Long userId) {
        User user = userRepo.findById(userId).orElseThrow(() -> new ApiException(401, "UNAUTHORIZED"));
        return userInfo(user);
    }

    private UserInfo userInfo(User user) {
        return UserInfo.builder().id(user.getId()).username(user.getUsername()).fullName(user.getFullName())
                .role(user.getRole().name()).email(user.getEmail()).phone(user.getPhone()).build();
    }

    private LoginRes issueTokens(User u, String ip, String ua) {
        String jtiA = UUID.randomUUID().toString();
        String jtiR = UUID.randomUUID().toString();

        String access = jwt.generateAccess(u.getId(), u.getUsername(), u.getRole().name(), jtiA);
        String refresh = jwt.generateRefresh(u.getId(), jtiR);

        LocalDateTime accessExp = LocalDateTime.now().plusNanos(jwt.remainingMs(access, true) * 1_000_000L);
        LocalDateTime refreshExp = LocalDateTime.now().plusNanos(jwt.remainingMs(refresh, false) * 1_000_000L);
        String safeIp = normalizeIp(ip);
        String safeUa = normalizeUserAgent(ua);

        tokenRepo.save(AuthToken.builder()
                .userId(u.getId()).tokenType(TokenType.ACCESS)
                .tokenHash(sha256(access)).jti(jtiA)
                .userAgent(safeUa).ipAddress(safeIp).expiresAt(accessExp)
                .success(true).build());

        tokenRepo.save(AuthToken.builder()
                .userId(u.getId()).tokenType(TokenType.REFRESH)
                .tokenHash(sha256(refresh)).jti(jtiR)
                .userAgent(safeUa).ipAddress(safeIp).expiresAt(refreshExp)
                .success(true).build());

        return LoginRes.builder()
                .accessToken(access).refreshToken(refresh)
                .user(userInfo(u))
                .build();
    }

    private void logAttempt(Long userId, String username, String ip, String ua, boolean ok, String reason) {
        tokenRepo.save(AuthToken.builder()
                .userId(userId).username(username)
                .tokenType(TokenType.LOGIN_ATTEMPT)
                .ipAddress(normalizeIp(ip)).userAgent(normalizeUserAgent(ua))
                .success(ok).failReason(reason).build());
    }

    private static String normalizeUserAgent(String ua) {
        if (ua == null || ua.isBlank()) return null;
        String trimmed = ua.trim();
        return trimmed.length() > MAX_USER_AGENT_LEN ? trimmed.substring(0, MAX_USER_AGENT_LEN) : trimmed;
    }

    private static String normalizeIp(String ip) {
        if (ip == null || ip.isBlank()) return null;
        String trimmed = ip.trim();
        return trimmed.length() > MAX_IP_LEN ? trimmed.substring(0, MAX_IP_LEN) : trimmed;
    }

    static String sha256(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] h = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) { throw new RuntimeException(e); }
    }
}
