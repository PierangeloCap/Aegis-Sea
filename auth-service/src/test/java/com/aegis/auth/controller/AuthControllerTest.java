package com.aegis.auth.controller;

import com.aegis.auth.dto.AuthResponse;
import com.aegis.auth.entity.User;
import com.aegis.auth.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import com.aegis.auth.config.SecurityConfig;
import org.springframework.context.annotation.Import;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    @Test
    void registerShouldReturn201WhenRequestIsValid() throws Exception {
        AuthResponse response = AuthResponse.of("jwt-123", "cmd@aegis.mil", "Mario Rossi", User.Role.COMMANDER);
        when(authService.register(any())).thenReturn(response);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "fullName": "Mario Rossi",
                          "email": "cmd@aegis.mil",
                          "password": "Secret123",
                          "role": "COMMANDER"
                        }
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").value("jwt-123"))
                .andExpect(jsonPath("$.role").value("COMMANDER"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"));
    }

    @Test
    void registerShouldReturn409WhenEmailAlreadyExists() throws Exception {
        when(authService.register(any()))
                .thenThrow(new IllegalArgumentException("Email già registrata: dup@aegis.mil"));

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "fullName": "Test",
                          "email": "dup@aegis.mil",
                          "password": "Secret123"
                        }
                        """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Email già registrata: dup@aegis.mil"));
    }

    @Test
    void registerShouldReturn400WithFieldsWhenValidationFails() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "fullName": "",
                          "email": "non-valida",
                          "password": "123"
                        }
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fields.fullName").exists())
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.password").exists());
    }

    @Test
    void loginShouldReturn200WhenCredentialsValid() throws Exception {
        AuthResponse response = AuthResponse.of("jwt-login", "op@aegis.mil", "Luca", User.Role.OPERATOR);
        when(authService.login(any())).thenReturn(response);

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "email": "op@aegis.mil",
                          "password": "Secret123"
                        }
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-login"))
                .andExpect(jsonPath("$.role").value("OPERATOR"));
    }

    @Test
    void loginShouldReturn401WhenBadCredentials() throws Exception {
        when(authService.login(any())).thenThrow(new BadCredentialsException("Credenziali non valide"));

        mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "email": "op@aegis.mil",
                          "password": "WrongPassword"
                        }
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Credenziali non valide"));
    }
}