package com.backend.entity;

import com.backend.enums.TokenType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthTokenTest {

    @Test
    void builderDefaultsSuccessToFalse() {
        AuthToken token = AuthToken.builder()
                .tokenType(TokenType.LOGIN_ATTEMPT)
                .build();

        assertFalse(token.isSuccess());
    }

    @Test
    void builderKeepsExplicitSuccessValue() {
        AuthToken token = AuthToken.builder()
                .tokenType(TokenType.ACCESS)
                .success(true)
                .build();

        assertTrue(token.isSuccess());
    }
}
