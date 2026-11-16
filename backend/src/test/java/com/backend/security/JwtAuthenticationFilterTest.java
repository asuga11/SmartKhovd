package com.backend.security;

import com.backend.entity.AuthToken;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.enums.TokenType;
import com.backend.repository.AuthTokenRepository;
import com.backend.repository.UserRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import java.time.LocalDateTime;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void downstreamFailureIsPropagatedAndRequestIsNeverExecutedTwice() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/v1/jobs");
        request.addHeader("Authorization", "Bearer invalid");
        var response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        doThrow(new ServletException("downstream failure")).when(chain).doFilter(request, response);
        var filter = new JwtAuthenticationFilter(mock(JwtService.class), mock(AuthTokenRepository.class), mock(UserRepository.class));
        assertThrows(ServletException.class, () -> filter.doFilter(request, response, chain));
        verify(chain, times(1)).doFilter(request, response);
    }

    @Test
    void storedTokenMustBelongToJwtUserAndBeAnAccessToken() throws Exception {
        JwtService jwt = mock(JwtService.class);
        AuthTokenRepository tokens = mock(AuthTokenRepository.class);
        UserRepository users = mock(UserRepository.class);
        Claims claims = mock(Claims.class);
        when(jwt.isValidAccess("access")).thenReturn(true);
        when(jwt.parseAccess("access")).thenReturn(claims);
        when(jwt.getJti(claims)).thenReturn("jti");
        when(jwt.getUserId(claims)).thenReturn(1L);
        when(users.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).role(Role.WORKER).build()));
        AuthToken token = AuthToken.builder().userId(2L).tokenType(TokenType.ACCESS).expiresAt(LocalDateTime.now().plusMinutes(10)).build();
        when(tokens.findByJti("jti")).thenReturn(Optional.of(token));
        var filter = new JwtAuthenticationFilter(jwt, tokens, users);
        for (int attempt = 0; attempt < 2; attempt++) {
            var request = new MockHttpServletRequest("GET", "/api/v1/jobs");
            request.addHeader("Authorization", "Bearer access");
            filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> assertNull(SecurityContextHolder.getContext().getAuthentication()));
            token.setUserId(1L); token.setTokenType(TokenType.REFRESH);
        }
    }
}
