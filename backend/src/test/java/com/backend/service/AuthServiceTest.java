package com.backend.service;

import com.backend.dto.AuthDtos.LoginReq;
import com.backend.entity.AuthToken;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.AuthTokenRepository;
import com.backend.repository.UserRepository;
import com.backend.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepo;

    @Mock
    private AuthTokenRepository tokenRepo;

    @Mock
    private PasswordEncoder encoder;

    @Mock
    private JwtService jwt;

    @InjectMocks
    private AuthService authService;

    @Test
    void successfulLoginOnlyRecordsSuccessfulAttemptsAndTokens() {
        User user = User.builder()
                .id(1L)
                .username("admin")
                .passwordHash("password-hash")
                .role(Role.ADMIN)
                .build();
        when(userRepo.findForLogin("admin")).thenReturn(Optional.of(user));
        when(encoder.matches("password", "password-hash")).thenReturn(true);
        when(jwt.generateAccess(any(), any(), any(), any())).thenReturn("access");
        when(jwt.generateRefresh(any(), any())).thenReturn("refresh");

        authService.login(new LoginReq("admin", "password"), "127.0.0.1", "test");

        ArgumentCaptor<AuthToken> captor = ArgumentCaptor.forClass(AuthToken.class);
        verify(tokenRepo, times(3)).save(captor.capture());
        List<AuthToken> savedTokens = captor.getAllValues();
        assertTrue(savedTokens.stream().allMatch(AuthToken::isSuccess));
        assertEquals(1, savedTokens.stream()
                .filter(token -> token.getTokenType().name().equals("LOGIN_ATTEMPT"))
                .count());
    }

    @Test
    void unknownUsernameIsRecordedAsFailedAttempt() {
        when(userRepo.findForLogin("missing")).thenReturn(Optional.empty());

        assertThrows(ApiException.class,
                () -> authService.login(new LoginReq("missing", "password"), "127.0.0.1", "test"));

        ArgumentCaptor<AuthToken> captor = ArgumentCaptor.forClass(AuthToken.class);
        verify(tokenRepo).save(captor.capture());
        assertFalse(captor.getValue().isSuccess());
        assertEquals("USER_NOT_FOUND", captor.getValue().getFailReason());
    }
}
