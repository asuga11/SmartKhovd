package com.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class DeploymentHostFilterTest {
    @Test
    void restrictsApplicationHostWithoutRestrictingRemoteUserAddresses() throws Exception {
        var filter = new DeploymentHostFilter("167.86.123.165");
        for (String host : new String[]{"167.86.123.165", "localhost", "127.0.0.1", "167.86.123.166", "example.com"}) {
            var request = new MockHttpServletRequest("POST", "/api/v1/auth/erp/login");
            request.setServerName(host);
            request.setRemoteAddr("203.0.113.25");
            var response = new MockHttpServletResponse();
            var continued = new AtomicBoolean();
            filter.doFilter(request, response, (req, res) -> continued.set(true));
            assertEquals(host.equals("167.86.123.165"), continued.get());
            if (!continued.get()) assertEquals(403, response.getStatus());
        }
    }

    @Test
    void permitsInternalHealthChecksAndUnrestrictedDevelopmentConfiguration() throws Exception {
        var health = new MockHttpServletRequest("GET", "/actuator/health");
        health.setServletPath("/actuator/health");
        var continued = new AtomicBoolean();
        new DeploymentHostFilter("167.86.123.165").doFilter(health, new MockHttpServletResponse(), (req, res) -> continued.set(true));
        assertTrue(continued.get());
        continued.set(false);
        new DeploymentHostFilter("").doFilter(new MockHttpServletRequest("GET", "/api/v1/jobs"), new MockHttpServletResponse(), (req, res) -> continued.set(true));
        assertTrue(continued.get());
    }
}
