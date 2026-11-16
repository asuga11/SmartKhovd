package com.backend.security;

import com.backend.config.JwtProperties;
import io.jsonwebtoken.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Date;
import java.util.Map;

@Slf4j
@Service
public class JwtService {

    private final JwtProperties props;
    private final SecretKey accessKey;
    private final SecretKey refreshKey;

    // === ГАРААР БИЧСЭН CONSTRUCTOR ===
    public JwtService(
            JwtProperties props,
            @Qualifier("jwtAccessKey")  SecretKey accessKey,
            @Qualifier("jwtRefreshKey") SecretKey refreshKey) {
        this.props = props;
        this.accessKey = accessKey;
        this.refreshKey = refreshKey;
    }

    /* ============ GENERATE ============ */

    public String generateAccess(Long userId, String username, String role, String jti) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + props.getAccessExpirationMs());

        return Jwts.builder()
                .subject(userId.toString())
                .claims(Map.of(
                        "uid", userId,
                        "username", username,
                        "role", role,
                        "jti", jti,
                        "type", "ACCESS"
                ))
                .issuedAt(now)
                .expiration(exp)
                .signWith(accessKey)
                .compact();
    }

    public String generateRefresh(Long userId, String jti) {
        Date now = new Date();
        Date exp = new Date(now.getTime() + props.getRefreshExpirationMs());

        return Jwts.builder()
                .subject(userId.toString())
                .claims(Map.of(
                        "uid", userId,
                        "jti", jti,
                        "type", "REFRESH"
                ))
                .issuedAt(now)
                .expiration(exp)
                .signWith(refreshKey)
                .compact();
    }

    /* ============ PARSE ============ */

    public Claims parseAccess(String token) {
        return Jwts.parser()
                .verifyWith(accessKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public Claims parseRefresh(String token) {
        return Jwts.parser()
                .verifyWith(refreshKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /* ============ HELPERS ============ */

    public Long getUserId(Claims claims) {
        Object uid = claims.get("uid");
        if (uid instanceof Number n) return n.longValue();
        return Long.valueOf(claims.getSubject());
    }

    public String getUsername(Claims claims) { return claims.get("username", String.class); }
    public String getRole(Claims claims)     { return claims.get("role", String.class); }
    public String getJti(Claims claims)      { return claims.get("jti", String.class); }
    public String getType(Claims claims)     { return claims.get("type", String.class); }
    public Date   getExpiration(Claims c)    { return c.getExpiration(); }

    public boolean isValidAccess(String token) {
        try {
            Claims c = parseAccess(token);
            return "ACCESS".equals(getType(c)) && c.getExpiration().after(new Date());
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid access token: {}", e.getMessage());
            return false;
        }
    }

    public boolean isValidRefresh(String token) {
        try {
            Claims c = parseRefresh(token);
            return "REFRESH".equals(getType(c)) && c.getExpiration().after(new Date());
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid refresh token: {}", e.getMessage());
            return false;
        }
    }

    public long remainingMs(String token, boolean access) {
        Claims c = access ? parseAccess(token) : parseRefresh(token);
        return c.getExpiration().getTime() - System.currentTimeMillis();
    }
}