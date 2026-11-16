package com.backend.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantMembershipFilterTest {
    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
        TenantContextHolder.clear();
    }

    @Test
    void explicitMissingWorkspaceNeverFallsBackToAnotherWorkspace() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE id=? AND status='ACTIVE'",
                Integer.class, 999L)).thenReturn(0);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                1L, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        var request = new MockHttpServletRequest("GET", "/api/v1/jobs");
        request.setServletPath("/api/v1/jobs");
        request.addHeader("X-Workspace-ID", "999");
        var response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        new TenantMembershipFilter(jdbc).doFilter(request, response, chain);

        assertEquals(404, response.getStatus());
        verifyNoInteractions(chain);
        verify(jdbc).queryForObject("SELECT COUNT(*) FROM ten_tenants WHERE id=? AND status='ACTIVE'",
                Integer.class, 999L);
        verifyNoMoreInteractions(jdbc);
    }
}
