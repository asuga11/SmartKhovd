package com.backend.config;

import com.backend.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.*;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.jdbc.core.JdbcTemplate;
import com.backend.security.TenantMembershipFilter;
import org.springframework.security.web.access.expression.WebExpressionAuthorizationManager;

@Configuration
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtFilter;
    private final JdbcTemplate jdbcTemplate;

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public AuthenticationManager authManager(AuthenticationConfiguration cfg) throws Exception {
        return cfg.getAuthenticationManager();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(org.springframework.security.config.Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, error) -> {
                            response.setStatus(401);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"success\":false,\"message\":\"UNAUTHORIZED\",\"data\":null}");
                        })
                        .accessDeniedHandler((request, response, error) -> {
                            response.setStatus(403);
                            response.setContentType("application/json");
                            response.getWriter().write("{\"success\":false,\"message\":\"FORBIDDEN\",\"data\":null}");
                        }))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(
                                "/actuator/health",
                                "/actuator/info",
                                "/api/v1/auth/login",
                                "/api/v1/auth/admin/login", "/api/v1/auth/erp/login",
                                "/api/v1/auth/register",
                                "/api/v1/auth/refresh",
                                "/api/auth/login",
                                "/api/auth/admin/login", "/api/auth/erp/login",
                                "/api/auth/register",
                                "/api/auth/refresh",
                                "/api/v1/workspaces/logos/**",
                                "/api/workspaces/logos/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/files/**"
                        ).permitAll()
                        .requestMatchers("/api/v1/workspaces/*/join", "/api/workspaces/*/join").denyAll()
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/platform/users", "/api/platform/users").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/v1/platform/users/*", "/api/platform/users/*").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/platform/users/*", "/api/platform/users/*").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/platform/workspaces", "/api/platform/workspaces").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.DELETE, "/api/v1/platform/workspaces/*", "/api/platform/workspaces/*").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.PUT, "/api/v1/platform/workspaces/*/modules/meetings", "/api/platform/workspaces/*/modules/meetings").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/workspaces", "/api/workspaces").hasRole("ADMIN")
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/v1/organizations", "/api/v1/clubs").hasRole("ADMIN")
                        .requestMatchers(request -> java.util.Set.of("POST", "PUT", "PATCH", "DELETE").contains(request.getMethod())
                                && java.util.stream.Stream.of("/api/v1/platform", "/api/platform", "/api/v1/users", "/api/users", "/api/v1/workspaces", "/api/workspaces")
                                .anyMatch(prefix -> request.getRequestURI().substring(request.getContextPath().length()).equals(prefix)
                                        || request.getRequestURI().substring(request.getContextPath().length()).startsWith(prefix + "/")))
                        .access(new WebExpressionAuthorizationManager("isAuthenticated() and !hasRole('ADMIN')"))
                        .requestMatchers("/api/v1/platform/**", "/api/platform/**", "/api/v1/users/**", "/api/users/**").hasRole("ADMIN")
                        .requestMatchers(
                                "/api/v1/jobs/**", "/api/jobs/**", "/api/v1/requests/**", "/api/requests/**",
                                "/api/v1/departments/**", "/api/departments/**", "/api/v1/files/**", "/api/files/**",
                                "/api/v1/logs/**", "/api/logs/**", "/api/v1/dashboard/**", "/api/v1/members/**",
                                "/api/v1/notifications/**", "/api/notifications/**", "/api/v1/reports/**", "/api/reports/**",
                                "/api/v1/organizations/**", "/api/v1/clubs/**", "/api/v1/tenants/**",
                                "/api/v1/roles/**", "/api/v1/modules/**", "/api/v1/audit-logs/**", "/api/v1/invitations/**",
                                "/api/v1/workspaces/*/overview", "/api/workspaces/*/overview",
                                "/api/v1/workspaces/*/departments/**", "/api/workspaces/*/departments/**",
                                "/api/v1/workspaces/*/meetings/**", "/api/workspaces/*/meetings/**",
                                "/api/v1/workspaces/*/members/profiles", "/api/workspaces/*/members/profiles",
                                "/api/v1/workspaces/*/members/*/profile", "/api/workspaces/*/members/*/profile",
                                "/api/v1/workspaces/*/members/me/employment", "/api/workspaces/*/members/me/employment"
                        ).access(new WebExpressionAuthorizationManager("isAuthenticated() and !hasRole('ADMIN')"))
                        .requestMatchers("/api/v1/auth/**", "/api/auth/**").authenticated()
                        .requestMatchers("/api/v1/workspaces/**").authenticated()
                        .requestMatchers("/api/workspaces/**").authenticated()
                        .requestMatchers("/api/v1/**").authenticated()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterAfter(new TenantMembershipFilter(jdbcTemplate), JwtAuthenticationFilter.class);

        return http.build();
    }
}
