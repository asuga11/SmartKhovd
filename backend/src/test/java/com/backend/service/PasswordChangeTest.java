package com.backend.service;

import com.backend.dto.AuthDtos.*;
import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.exception.ApiException;
import com.backend.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
class PasswordChangeTest {
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;
    @Autowired WebApplicationContext context;
    private static final String OLD = "old-password";
    private static final String NEW = "Newpass8";

    User user(Role role) {
        return users.save(User.builder().username(UUID.randomUUID().toString()).passwordHash(encoder.encode(OLD)).role(role).build());
    }
    LoginRes login(User user) { return auth.login(new LoginReq(user.getUsername(), OLD), "127.0.0.1", "test"); }
    MockMvc mvc() { return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build(); }

    @Test void eightCharacterPasswordWorksForMembersAndAdminsAndRevokesOldSessions() throws Exception {
        for (Role role : new Role[]{Role.WORKER, Role.ADMIN}) {
            User user = user(role);
            var first = login(user);
            var second = login(user);
            var mvc = mvc();
            var result = mvc.perform(post("/api/v1/auth/change-password").header("Authorization", "Bearer " + first.getAccessToken())
                    .contentType("application/json").content(json.writeValueAsString(new ChangePasswordReq(OLD, NEW))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.accessToken").isNotEmpty())
                    .andReturn().getResponse().getContentAsString();
            var updated = json.readTree(result).path("data");
            assertTrue(encoder.matches(NEW, users.findById(user.getId()).orElseThrow().getPasswordHash()));
            assertFalse(encoder.matches(OLD, users.findById(user.getId()).orElseThrow().getPasswordHash()));
            for (var session : new LoginRes[]{first, second}) {
                mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + session.getAccessToken())).andExpect(status().isUnauthorized());
            }
            mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + updated.path("accessToken").asText()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(user.getId()));
            assertNotNull(auth.refresh(updated.path("refreshToken").asText(), "127.0.0.1", "test"));
            assertEquals(401, assertThrows(ApiException.class, () -> auth.login(new LoginReq(user.getUsername(), OLD), "127.0.0.1", "test")).getStatus());
            assertNotNull(auth.login(new LoginReq(user.getUsername(), NEW), "127.0.0.1", "test"));
            // Refresh-token replay intentionally revokes every session, so verify it last.
            for (var session : new LoginRes[]{first, second})
                assertEquals(401, assertThrows(ApiException.class, () -> auth.refresh(session.getRefreshToken(), "127.0.0.1", "test")).getStatus());
        }
    }

    @Test void wrongCurrentPasswordPreservesPasswordAndSessionAndRepeatedFailuresLockTheAccount() throws Exception {
        User user = user(Role.WORKER);
        var session = login(user);
        String originalHash = users.findById(user.getId()).orElseThrow().getPasswordHash();
        assertEquals(400, assertThrows(ApiException.class, () -> auth.changePassword(user.getId(), new ChangePasswordReq("wrong", NEW), "127.0.0.1", "test")).getStatus());
        assertEquals(originalHash, users.findById(user.getId()).orElseThrow().getPasswordHash());
        mvc().perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + session.getAccessToken())).andExpect(status().isOk());
        for (int i = 1; i < 5; i++) assertThrows(ApiException.class, () -> auth.changePassword(user.getId(), new ChangePasswordReq("wrong", NEW), "127.0.0.1", "test"));
        assertEquals(5, users.findById(user.getId()).orElseThrow().getFailedAttempts());
        assertEquals(423, assertThrows(ApiException.class, () -> auth.changePassword(user.getId(), new ChangePasswordReq(OLD, NEW), "127.0.0.1", "test")).getStatus());
    }

    @Test void shortBlankAndOverlongUtf8PasswordsAreRejectedWithoutChangingTheAccount() throws Exception {
        User user = user(Role.MEMBER);
        var session = login(user);
        for (String invalid : new String[]{"1234567", "        ", "а".repeat(37)}) {
            mvc().perform(post("/api/v1/auth/change-password").header("Authorization", "Bearer " + session.getAccessToken())
                    .contentType("application/json").content(json.writeValueAsString(new ChangePasswordReq(OLD, invalid))))
                    .andExpect(status().isBadRequest());
            assertTrue(encoder.matches(OLD, users.findById(user.getId()).orElseThrow().getPasswordHash()));
        }
    }

    @Test void authenticationIsRequiredAndThePasswordAlwaysBelongsToTheCaller() throws Exception {
        var mvc = mvc();
        mvc.perform(post("/api/v1/auth/change-password").contentType("application/json")
                .content(json.writeValueAsString(new ChangePasswordReq(OLD, NEW)))).andExpect(status().isUnauthorized());
        User caller = user(Role.WORKER), other = user(Role.WORKER);
        var session = login(caller);
        mvc.perform(post("/api/v1/auth/change-password").header("Authorization", "Bearer " + session.getAccessToken())
                .contentType("application/json").content(json.writeValueAsString(java.util.Map.of("currentPassword", OLD, "newPassword", NEW, "userId", other.getId()))))
                .andExpect(status().isOk());
        assertTrue(encoder.matches(NEW, users.findById(caller.getId()).orElseThrow().getPasswordHash()));
        assertTrue(encoder.matches(OLD, users.findById(other.getId()).orElseThrow().getPasswordHash()));
    }

    @Test void registrationAcceptsEightCharactersAndRejectsSeven() throws Exception {
        var mvc = mvc();
        for (int length : new int[]{7, 8}) {
            var request = post("/api/v1/auth/register").contentType("application/json").content(json.writeValueAsString(
                    new RegisterReq("Test User", UUID.randomUUID() + "@example.com", "x".repeat(length))));
            mvc.perform(request).andExpect(length == 8 ? status().isOk() : status().isBadRequest());
        }
    }
}
