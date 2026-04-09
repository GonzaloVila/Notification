package com.platform.api.web.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.api.application.auth.dto.AuthDtos;
import com.platform.api.application.auth.service.AuthService;
import com.platform.api.infrastructure.exception.ConflictException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuthController.class)
@DisplayName("AuthController integration tests")
class AuthControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @MockBean private AuthService authService;
    // Required by Spring Security auto-config in slice tests
    @MockBean private com.platform.api.security.jwt.JwtService jwtService;
    @MockBean private org.springframework.security.core.userdetails.UserDetailsService userDetailsService;
    @MockBean private com.platform.api.security.filters.JwtAuthenticationFilter jwtAuthFilter;

    @Test
    @DisplayName("POST /api/v1/auth/register — 201 with tokens on success")
    void register_returns201() throws Exception {
        AuthDtos.RegisterRequest request = new AuthDtos.RegisterRequest();
        request.setEmail("alice@example.com");
        request.setPassword("password123");
        request.setFirstName("Alice");
        request.setLastName("Smith");

        AuthDtos.AuthResponse response = new AuthDtos.AuthResponse("access", "refresh", 86400000L);
        when(authService.register(any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("access"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    @DisplayName("POST /api/v1/auth/register — 400 on validation failure")
    void register_returns400_onValidationFailure() throws Exception {
        AuthDtos.RegisterRequest request = new AuthDtos.RegisterRequest();
        request.setEmail("not-an-email");
        request.setPassword("short");  // too short
        request.setFirstName("");      // blank
        request.setLastName("Smith");

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors").exists());
    }

    @Test
    @DisplayName("POST /api/v1/auth/register — 409 when email already exists")
    void register_returns409_onConflict() throws Exception {
        AuthDtos.RegisterRequest request = new AuthDtos.RegisterRequest();
        request.setEmail("existing@example.com");
        request.setPassword("password123");
        request.setFirstName("Bob");
        request.setLastName("Jones");

        when(authService.register(any())).thenThrow(new ConflictException("Email already in use"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("POST /api/v1/auth/login — 401 on bad credentials")
    void login_returns401_onBadCredentials() throws Exception {
        AuthDtos.LoginRequest request = new AuthDtos.LoginRequest();
        request.setEmail("alice@example.com");
        request.setPassword("wrong");

        when(authService.login(any())).thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized());
    }
}
