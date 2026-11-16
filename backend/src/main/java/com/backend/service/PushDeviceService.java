package com.backend.service;

import com.backend.exception.ApiException;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PushDeviceService {
    public static final String UUID_PATTERN = "[0-9a-fA-F]{8}-(?:[0-9a-fA-F]{4}-){3}[0-9a-fA-F]{12}";
    private final JdbcTemplate jdbc;

    public record Registration(@NotBlank @Pattern(regexp = UUID_PATTERN) String installationId,
                               @NotBlank @Size(max = 255) @Pattern(regexp = "(?:ExponentPushToken|ExpoPushToken)\\[[A-Za-z0-9_-]+\\]") String expoPushToken,
                               @NotBlank @Pattern(regexp = "android|ios") String platform,
                               @NotBlank @Pattern(regexp = UUID_PATTERN) String projectId) {}

    @Transactional
    public void register(Long userId, Registration request) {
        Long activeUser = jdbc.query("SELECT id FROM users WHERE id=? AND is_active=TRUE AND role<>'ADMIN' FOR UPDATE",
                rs -> rs.next() ? rs.getLong(1) : null, userId);
        if (activeUser == null) throw new ApiException(403, "ERP_ACCOUNT_REQUIRED");
        String installation = request.installationId().toLowerCase(Locale.ROOT);
        String project = request.projectId().toLowerCase(Locale.ROOT);
        String token = request.expoPushToken();
        String hash = tokenHash(token);
        var existing = jdbc.query("""
                SELECT id,user_id,token,active,registration_id FROM app_push_devices
                WHERE installation_id=? AND project_id=? FOR UPDATE
                """, rs -> rs.next() ? new Device(rs.getLong(1), rs.getLong(2), rs.getString(3),
                rs.getBoolean(4), rs.getString(5)) : null, installation, project);
        jdbc.update("""
                UPDATE app_push_devices SET active=FALSE,token_hash=NULL,updated_at=CURRENT_TIMESTAMP
                WHERE token_hash=? AND (installation_id<>? OR project_id<>?)
                """, hash, installation, project);
        if (existing == null) {
            jdbc.update("""
                    INSERT INTO app_push_devices(user_id,installation_id,project_id,token,token_hash,platform,active,registration_id)
                    VALUES(?,?,?,?,?,?,TRUE,?)
                    """, userId, installation, project, token, hash, request.platform(), UUID.randomUUID().toString());
            return;
        }
        String registration = existing.active() && userId.equals(existing.userId()) && token.equals(existing.token())
                ? existing.registration() : UUID.randomUUID().toString();
        jdbc.update("""
                UPDATE app_push_devices SET user_id=?,token=?,token_hash=?,platform=?,active=TRUE,
                    registration_id=?,updated_at=CURRENT_TIMESTAMP WHERE id=?
                """, userId, token, hash, request.platform(), registration, existing.id());
    }

    @Transactional
    public void unregister(Long userId, String installationId) {
        if (!installationId.matches(UUID_PATTERN)) throw new ApiException(400, "INVALID_INSTALLATION_ID");
        jdbc.update("""
                UPDATE app_push_devices SET active=FALSE,token_hash=NULL,updated_at=CURRENT_TIMESTAMP
                WHERE user_id=? AND installation_id=? AND active=TRUE
                """, userId, installationId.toLowerCase(Locale.ROOT));
    }

    void deactivateAll(Long userId) {
        // Serialize logout with device registration for the account.
        jdbc.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE", Long.class, userId);
        jdbc.update("""
                UPDATE app_push_devices SET active=FALSE,token_hash=NULL,updated_at=CURRENT_TIMESTAMP
                WHERE user_id=? AND active=TRUE
                """, userId);
    }

    private static String tokenHash(String token) {
        // The two Expo token prefixes are aliases for the same underlying token.
        String key = token.substring(token.indexOf('[') + 1, token.length() - 1);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record Device(long id, Long userId, String token, boolean active, String registration) {}
}
