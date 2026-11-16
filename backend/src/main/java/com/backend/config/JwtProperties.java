package com.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "app.jwt")
public class JwtProperties {

    /** Access token-ийн secret (>=32 тэмдэгт) */
    private String accessSecret;

    /** Refresh token-ийн secret (>=32 тэмдэгт) */
    private String refreshSecret;

    /** Access token-ийн хугацаа (ms). Default: 15 минут */
    private long accessExpirationMs = 900_000L;

    /** Refresh token-ийн хугацаа (ms). Default: 7 өдөр */
    private long refreshExpirationMs = 604_800_000L;
}
