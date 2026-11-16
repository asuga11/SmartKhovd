package com.backend.config;

import com.backend.entity.User;
import com.backend.enums.Role;
import com.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import org.mockito.ArgumentCaptor;

class AdminUserInitializerTest {

    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private AdminUserInitializer initializer;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        initializer = new AdminUserInitializer(userRepository, passwordEncoder);
        ReflectionTestUtils.setField(initializer, "adminUsername", "90100689");
        ReflectionTestUtils.setField(initializer, "adminPassword", "Admin123");
    }

    @Test
    void createsAdminWithEncodedPasswordWhenItDoesNotExist() throws Exception {
        when(userRepository.existsByUsername("90100689")).thenReturn(false);
        when(passwordEncoder.encode("Admin123")).thenReturn("encoded-password");

        initializer.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User admin = userCaptor.getValue();
        assertEquals("90100689", admin.getUsername());
        assertEquals("encoded-password", admin.getPasswordHash());
        assertEquals(Role.ADMIN, admin.getRole());
        assertTrue(admin.getIsActive());
    }

    @Test
    void repairsExistingUserToAdminWhenNeeded() throws Exception {
        when(userRepository.existsByUsername("90100689")).thenReturn(true);
        User existing = User.builder()
                .username("90100689")
                .role(Role.MEMBER)
                .isActive(false)
                .build();
        when(userRepository.findByUsername("90100689")).thenReturn(java.util.Optional.of(existing));

        initializer.run(new DefaultApplicationArguments());

        verify(userRepository).save(existing);
        assertEquals(Role.ADMIN, existing.getRole());
        assertTrue(existing.getIsActive());
        verifyNoInteractions(passwordEncoder);
    }
}
