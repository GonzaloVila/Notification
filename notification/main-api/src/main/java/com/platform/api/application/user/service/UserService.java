package com.platform.api.application.user.service;

import com.platform.api.application.user.dto.UserDtos;
import com.platform.api.application.user.mapper.UserMapper;
import com.platform.api.domain.event.PasswordChangedEvent;
import com.platform.api.domain.role.Role;
import com.platform.api.domain.role.RoleRepository;
import com.platform.api.domain.user.User;
import com.platform.api.domain.user.UserRepository;
import com.platform.api.infrastructure.exception.ConflictException;
import com.platform.api.infrastructure.exception.ResourceNotFoundException;
import com.platform.api.infrastructure.messaging.EventPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final UserMapper userMapper;
    private final EventPublisher eventPublisher;

    @Value("${app.rabbitmq.routing-keys.password-changed}")
    private String passwordChangedRoutingKey;

    @Transactional(readOnly = true)
    public Page<UserDtos.UserResponse> findAll(Pageable pageable) {
        return userRepository.findAll(pageable).map(userMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public UserDtos.UserResponse findById(Long id) {
        return userRepository.findById(id)
                .map(userMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));
    }

    @Transactional(readOnly = true)
    public UserDtos.UserResponse findByEmail(String email) {
        return userRepository.findByEmail(email)
                .map(userMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));
    }

    @Transactional
    public UserDtos.UserResponse updateProfile(Long id, UserDtos.UpdateProfileRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        user.setFirstName(request.getFirstName());
        user.setLastName(request.getLastName());

        User saved = userRepository.save(user);
        log.info("Profile updated for user [{}]", id);
        return userMapper.toResponse(saved);
    }

    @Transactional
    public void changePassword(Long id, UserDtos.ChangePasswordRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", id));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw new BadCredentialsException("Current password is incorrect");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        log.info("Password changed for user [{}]", id);
        eventPublisher.publish(passwordChangedRoutingKey,
                PasswordChangedEvent.of(user.getId(), user.getEmail()));
    }

    @Transactional
    public UserDtos.UserResponse assignRole(Long userId, UserDtos.AssignRoleRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));

        Role role = roleRepository.findByName(request.getRoleName())
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", request.getRoleName()));

        user.getRoles().add(role);
        User saved = userRepository.save(user);
        log.info("Role [{}] assigned to user [{}]", request.getRoleName(), userId);
        return userMapper.toResponse(saved);
    }

    @Transactional
    public void toggleEnabled(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", userId));
        user.setEnabled(!user.isEnabled());
        userRepository.save(user);
        log.info("User [{}] enabled status set to [{}]", userId, user.isEnabled());
    }
}
