package com.platform.api.application.user;

import com.platform.api.application.user.dto.UserDtos;
import com.platform.api.application.user.mapper.UserMapper;
import com.platform.api.application.user.service.UserService;
import com.platform.api.domain.role.Role;
import com.platform.api.domain.role.RoleRepository;
import com.platform.api.domain.user.User;
import com.platform.api.domain.user.UserRepository;
import com.platform.api.infrastructure.exception.ConflictException;
import com.platform.api.infrastructure.exception.ResourceNotFoundException;
import com.platform.api.infrastructure.messaging.EventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("UserService unit tests")
class UserServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private UserMapper userMapper;
    @Mock private EventPublisher eventPublisher;

    @InjectMocks
    private UserService userService;

    private User testUser;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(userService, "passwordChangedRoutingKey", "user.password.changed");

        testUser = User.builder()
                .id(1L)
                .email("alice@example.com")
                .password("encoded-password")
                .firstName("Alice")
                .lastName("Smith")
                .enabled(true)
                .roles(Set.of(Role.builder().id(1L).name("ROLE_USER").build()))
                .build();
    }

    @Test
    @DisplayName("findById() — returns user response when found")
    void findById_found() {
        UserDtos.UserResponse expected = UserDtos.UserResponse.builder()
                .id(1L).email("alice@example.com").build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userMapper.toResponse(testUser)).thenReturn(expected);

        UserDtos.UserResponse result = userService.findById(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getEmail()).isEqualTo("alice@example.com");
    }

    @Test
    @DisplayName("findById() — throws ResourceNotFoundException when not found")
    void findById_notFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User");
    }

    @Test
    @DisplayName("changePassword() — succeeds with correct current password")
    void changePassword_success() {
        UserDtos.ChangePasswordRequest request = new UserDtos.ChangePasswordRequest();
        request.setCurrentPassword("old-password");
        request.setNewPassword("new-password-secure");

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("old-password", "encoded-password")).thenReturn(true);
        when(passwordEncoder.encode("new-password-secure")).thenReturn("new-encoded");
        when(userRepository.save(any(User.class))).thenReturn(testUser);

        userService.changePassword(1L, request);

        verify(userRepository).save(argThat(u -> u.getPassword().equals("new-encoded")));
        verify(eventPublisher).publish(eq("user.password.changed"), any());
    }

    @Test
    @DisplayName("changePassword() — throws BadCredentialsException when current password is wrong")
    void changePassword_wrongCurrentPassword() {
        UserDtos.ChangePasswordRequest request = new UserDtos.ChangePasswordRequest();
        request.setCurrentPassword("wrong-password");
        request.setNewPassword("new-password-secure");

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(passwordEncoder.matches("wrong-password", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> userService.changePassword(1L, request))
                .isInstanceOf(BadCredentialsException.class);

        verify(userRepository, never()).save(any());
        verify(eventPublisher, never()).publish(any(), any());
    }

    @Test
    @DisplayName("assignRole() — appends new role to user")
    void assignRole_success() {
        Role adminRole = Role.builder().id(2L).name("ROLE_ADMIN").build();
        UserDtos.AssignRoleRequest request = new UserDtos.AssignRoleRequest();
        request.setRoleName("ROLE_ADMIN");

        UserDtos.UserResponse expected = UserDtos.UserResponse.builder()
                .id(1L).roles(Set.of("ROLE_USER", "ROLE_ADMIN")).build();

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(roleRepository.findByName("ROLE_ADMIN")).thenReturn(Optional.of(adminRole));
        when(userRepository.save(any())).thenReturn(testUser);
        when(userMapper.toResponse(any())).thenReturn(expected);

        UserDtos.UserResponse result = userService.assignRole(1L, request);

        assertThat(result.getRoles()).contains("ROLE_ADMIN");
    }

    @Test
    @DisplayName("toggleEnabled() — flips the enabled flag")
    void toggleEnabled() {
        assertThat(testUser.isEnabled()).isTrue();

        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(userRepository.save(any())).thenReturn(testUser);

        userService.toggleEnabled(1L);

        verify(userRepository).save(argThat(u -> !u.isEnabled()));
    }
}
