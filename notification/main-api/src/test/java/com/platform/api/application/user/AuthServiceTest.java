package com.platform.api.application.auth;

import com.platform.api.application.auth.dto.AuthDtos;
import com.platform.api.application.auth.service.AuthService;
import com.platform.api.domain.role.Role;
import com.platform.api.domain.role.RoleRepository;
import com.platform.api.domain.user.User;
import com.platform.api.domain.user.UserRepository;
import com.platform.api.infrastructure.exception.ConflictException;
import com.platform.api.infrastructure.messaging.EventPublisher;
import com.platform.api.security.jwt.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("AuthService unit tests")
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserDetailsService userDetailsService;
    @Mock private EventPublisher eventPublisher;

    @InjectMocks
    private AuthService authService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(authService, "jwtExpiration", 86400000L);
        ReflectionTestUtils.setField(authService, "userRegisteredRoutingKey", "user.registered");
    }

    @Test
    @DisplayName("register() — happy path creates user, returns tokens, publishes event")
    void register_happyPath() {
        // Arrange
        AuthDtos.RegisterRequest request = new AuthDtos.RegisterRequest();
        request.setEmail("alice@example.com");
        request.setPassword("password123");
        request.setFirstName("Alice");
        request.setLastName("Smith");

        Role userRole = Role.builder().id(1L).name("ROLE_USER").build();
        User savedUser = User.builder()
                .id(42L).email("alice@example.com")
                .firstName("Alice").lastName("Smith")
                .password("encoded").roles(java.util.Set.of(userRole))
                .build();

        UserDetails userDetails = mock(UserDetails.class);

        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(roleRepository.findByName("ROLE_USER")).thenReturn(Optional.of(userRole));
        when(passwordEncoder.encode("password123")).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(userDetailsService.loadUserByUsername("alice@example.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("refresh-token");

        // Act
        AuthDtos.AuthResponse response = authService.register(request);

        // Assert
        assertThat(response.getAccessToken()).isEqualTo("access-token");
        assertThat(response.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");

        verify(userRepository).save(any(User.class));
        verify(eventPublisher).publish(eq("user.registered"), any());
    }

    @Test
    @DisplayName("register() — throws ConflictException when email already exists")
    void register_emailAlreadyExists_throwsConflict() {
        AuthDtos.RegisterRequest request = new AuthDtos.RegisterRequest();
        request.setEmail("existing@example.com");
        request.setPassword("password123");
        request.setFirstName("Bob");
        request.setLastName("Jones");

        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("Email already in use");

        verify(userRepository, never()).save(any());
        verify(eventPublisher, never()).publish(any(), any());
    }

    @Test
    @DisplayName("login() — delegates to AuthenticationManager and returns tokens")
    void login_happyPath() {
        AuthDtos.LoginRequest request = new AuthDtos.LoginRequest();
        request.setEmail("alice@example.com");
        request.setPassword("password123");

        UserDetails userDetails = mock(UserDetails.class);
        when(userDetailsService.loadUserByUsername("alice@example.com")).thenReturn(userDetails);
        when(jwtService.generateToken(userDetails)).thenReturn("access-token");
        when(jwtService.generateRefreshToken(userDetails)).thenReturn("refresh-token");

        AuthDtos.AuthResponse response = authService.login(request);

        assertThat(response.getAccessToken()).isEqualTo("access-token");
        verify(authenticationManager).authenticate(any());
    }
}
