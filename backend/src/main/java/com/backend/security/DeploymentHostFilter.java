package com.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class DeploymentHostFilter extends OncePerRequestFilter {
    private final Set<String> allowedHosts;

    public DeploymentHostFilter(@Value("${app.deployment.allowed-hosts:}") String hosts) {
        allowedHosts = Arrays.stream(hosts.split(",")).map(String::trim)
                .filter(host -> !host.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (allowedHosts.isEmpty() || "/actuator/health".equals(request.getServletPath())
                || allowedHosts.contains(request.getServerName())) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(403);
        response.setContentType("application/json");
        response.getWriter().write("{\"success\":false,\"message\":\"DEPLOYMENT_HOST_NOT_ALLOWED\",\"data\":null}");
    }
}
