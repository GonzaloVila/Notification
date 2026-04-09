package com.platform.api.application.auth.service;

import com.platform.api.application.auth.dto.AuthDtos;
import com.platform.api.domain.event.UserRegisteredEvent;
import com.platform.api.domain.role.Role;
import com.platform.api.domain.role.RoleRepository;
import com.platform.api.domain.user.User;
import com.platform.api.domain.user.UserRepository;
import com.platform.api.infrastructure.exception.ConflictException;
import com.platform.api.infrastructure.exception.ResourceNotFoundException;
import com.platform.api.infrastructure.messaging.EventPublisher;
import com.platform.api.security.jwt.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final EventPublisher eventPublisher;

    @Value("${app.jwt.expiration}")
    private long jwtExpiration;

    @Value("${app.rabbitmq.routing-keys.user-registered}")
    private String userRegisteredRoutingKey;

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ConflictException("Email already in use: " + request.getEmail());
        }

        Role userRole = roleRepository.findByName(Role.RoleName.ROLE_USER.name())
                .orElseThrow(() -> new ResourceNotFoundException("Role", "name", "ROLE_USER"));

        User user = User.builder()
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .roles(new HashSet<>(Set.of(userRole)))
                .enabled(true)
                .build();

        User saved = userRepository.save(user);
        log.info("New user registered with email [{}]", saved.getEmail());

        // Publish domain event asynchronously after commit
        eventPublisher.publish(userRegisteredRoutingKey,
                UserRegisteredEvent.of(saved.getId(), saved.getEmail(),
                        saved.getFirstName(), saved.getLastName()));

        UserDetails userDetails = userDetailsService.loadUserByUsername(saved.getEmail());
        String accessToken = jwtService.generateToken(userDetails);
        String refreshToken = jwtService.generateRefreshToken(userDetails);

        return new AuthDtos.AuthResponse(accessToken, refreshToken, jwtExpiration);
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest request) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        UserDetails userDetails = userDetailsService.loadUserByUsername(request.getEmail());
        String accessToken = jwtService.generateToken(userDetails);
        String refreshToken = jwtService.generateRefreshToken(userDetails);

        log.info("User [{}] logged in", request.getEmail());
        return new AuthDtos.AuthResponse(accessToken, refreshToken, jwtExpiration);
    }

    public AuthDtos.AuthResponse refresh(AuthDtos.RefreshTokenRequest request) {
        String email = jwtService.extractUsername(request.getRefreshToken());
        UserDetails userDetails = userDetailsService.loadUserByUsername(email);

        if (!jwtService.isTokenValid(request.getRefreshToken(), userDetails)) {
            throw new IllegalArgumentException("Invalid or expired refresh token");
        }

        String newAccessToken = jwtService.generateToken(userDetails);
        String newRefreshToken = jwtService.generateRefreshToken(userDetails);
        return new AuthDtos.AuthResponse(newAccessToken, newRefreshToken, jwtExpiration);
    }
}
