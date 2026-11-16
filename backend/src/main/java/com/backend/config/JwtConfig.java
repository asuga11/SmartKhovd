package com.backend.config;

import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

@Slf4j
@Configuration
@RequiredArgsConstructor
public class JwtConfig {

    private final JwtProperties props;

    @PostConstruct
    public void validate() {
        if (props.getAccessSecret() == null || props.getAccessSecret().length() < 32) {
            throw new IllegalStateException(
                    "app.jwt.access-secret must be at least 32 characters long (HS256)");
        }
        if (props.getRefreshSecret() == null || props.getRefreshSecret().length() < 32) {
            throw new IllegalStateException(
                    "app.jwt.refresh-secret must be at least 32 characters long (HS256)");
        }
        if (props.getAccessExpirationMs() <= 0) {
            throw new IllegalStateException("app.jwt.access-expiration-ms must be > 0");
        }
        if (props.getRefreshExpirationMs() <= 0) {
            throw new IllegalStateException("app.jwt.refresh-expiration-ms must be > 0");
        }
        log.info("JwtConfig loaded. Access expiry = {} ms, Refresh expiry = {} ms",
                props.getAccessExpirationMs(), props.getRefreshExpirationMs());
    }

    /** Access token-ийг гарын үсэг зурах / шалгах түлхүүр */
    @Bean(name = "jwtAccessKey")
    public SecretKey jwtAccessKey() {
        return Keys.hmacShaKeyFor(
                props.getAccessSecret().getBytes(StandardCharsets.UTF_8));
    }

    /** Refresh token-ийн түлхүүр (тусдаа) */
    @Bean(name = "jwtRefreshKey")
    public SecretKey jwtRefreshKey() {
        return Keys.hmacShaKeyFor(
                props.getRefreshSecret().getBytes(StandardCharsets.UTF_8));
    }
}