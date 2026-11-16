package com.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.*;

class CorsConfigTest {
    @Test
    void applicationDefaultsPermitLocalFrontendAgainstPublicBackend() throws Exception {
        for (String profile : new String[]{"application.properties", "application-prod.properties"}) {
            var properties = new java.util.Properties();
            try (var input = java.nio.file.Files.newInputStream(
                    java.nio.file.Path.of("src/main/resources", profile))) {
                properties.load(input);
            }
            var value = properties.getProperty("app.cors.allowed-origins");
            var origins = value.substring(value.indexOf(':') + 1, value.length() - 1);
            var config = new CorsConfig().corsConfigurationSource(origins)
                    .getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/v1/auth/admin/login"));
            assertNotNull(config);
            for (String origin : new String[]{"http://localhost:5173", "http://127.0.0.1:5173", "http://localhost:5174", "http://127.0.0.1:5174", "http://167.86.123.165:8088"}) {
                assertEquals(origin, config.checkOrigin(origin), profile);
            }
            assertTrue(config.getAllowedMethods().contains("POST"));
            assertTrue(config.getAllowedHeaders().contains("*"));
            assertNull(config.checkOrigin("http://167.86.123.166:5174"));
            assertNull(config.checkOrigin("http://localhost.attacker.example:5174"));
        }
    }

    @Test
    void serverIpOriginsAllowDifferentPortsButRejectOtherHosts() {
        var source = new CorsConfig().corsConfigurationSource("http://167.86.123.165:[*]");
        var config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/jobs"));
        assertNotNull(config);
        assertEquals("http://167.86.123.165", config.checkOrigin("http://167.86.123.165"));
        assertEquals("http://167.86.123.165:8088", config.checkOrigin("http://167.86.123.165:8088"));
        assertNull(config.checkOrigin("http://localhost:5174"));
        assertNull(config.checkOrigin("http://167.86.123.166:8088"));
    }
    @Test
    void onlyConfiguredOriginsAreAllowed() {
        var source = new CorsConfig().corsConfigurationSource(" https://erp.example.com, http://localhost:5174 ");
        var config = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/jobs"));
        assertNotNull(config);
        assertEquals("https://erp.example.com", config.checkOrigin("https://erp.example.com"));
        assertEquals("http://localhost:5174", config.checkOrigin("http://localhost:5174"));
        assertNull(config.checkOrigin("https://untrusted.example.com"));
    }
}
