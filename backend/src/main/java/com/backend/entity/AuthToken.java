package com.backend.entity;

import com.backend.enums.TokenType;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "auth_tokens")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuthToken {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(length = 100)
    private String username;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
    @Column(name = "token_type", nullable = false)
    private TokenType tokenType;

    @Column(name = "token_hash", length = 64)
    private String tokenHash;

    @Column(length = 36)
    private String jti;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(nullable = false)
    private boolean success;

    @Column(name = "fail_reason", length = 100)
    private String failReason;

    @Column(name = "issued_at", updatable = false)
    private LocalDateTime issuedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @PrePersist void onCreate() {
        if (issuedAt == null) issuedAt = LocalDateTime.now();
        if (expiresAt == null && (tokenType == TokenType.ACCESS || tokenType == TokenType.REFRESH)) {
            expiresAt = tokenType == TokenType.ACCESS
                    ? LocalDateTime.now().plusMinutes(15)
                    : LocalDateTime.now().plusDays(7);
        }
    }
}
