package com.backend.security;

import com.backend.entity.AuthToken;
import com.backend.enums.TokenType;
import com.backend.repository.AuthTokenRepository;
import com.backend.repository.UserRepository;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwt;
    private final AuthTokenRepository tokenRepo;
    private final UserRepository userRepo;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest req,
                                    @NonNull HttpServletResponse res,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {

        String header = req.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(req, res);
            return;
        }

        String token = header.substring(7);
        try {
            if (jwt.isValidAccess(token)) {
                Claims c = jwt.parseAccess(token);
                String jti = jwt.getJti(c);
                Long userId = jwt.getUserId(c);
                var currentUser = userRepo.findById(userId).orElse(null);
                AuthToken at = tokenRepo.findByJti(jti).orElse(null);
                if (currentUser != null && Boolean.TRUE.equals(currentUser.getIsActive())
                        && at != null && TokenType.ACCESS.equals(at.getTokenType())
                        && userId.equals(at.getUserId()) && at.getRevokedAt() == null
                        && at.getExpiresAt() != null && at.getExpiresAt().isAfter(LocalDateTime.now())) {
                    String role = currentUser.getRole().name();
                    var auth = new UsernamePasswordAuthenticationToken(userId, null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + role)));
                    auth.setDetails(new AuthDetails(userId, currentUser.getUsername(), role, jti));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                } else {
                    SecurityContextHolder.clearContext();
                }
            }
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
            SecurityContextHolder.clearContext();
        }
        // Downstream exceptions belong to the normal error handlers; never execute a request twice.
        chain.doFilter(req, res);
    }

    public record AuthDetails(Long userId, String username, String role, String jti) {}
}
