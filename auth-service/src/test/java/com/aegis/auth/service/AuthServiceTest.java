package com.aegis.auth.service;

import com.aegis.auth.dto.AuthResponse;
import com.aegis.auth.dto.LoginRequest;
import com.aegis.auth.dto.RegisterRequest;
import com.aegis.auth.entity.User;
import com.aegis.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    @Captor
    private ArgumentCaptor<User> userCaptor;

    @InjectMocks
    private AuthService authService;

    @Test
    void registerShouldDefaultToOperatorHashPasswordAndReturnJwt() {
        RegisterRequest request = new RegisterRequest("Luca Bianchi", "luca@aegis.mil", "Secret123", null);

        when(userRepository.existsByEmail("luca@aegis.mil")).thenReturn(false);
        when(passwordEncoder.encode("Secret123")).thenReturn("$2a$10$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(1L);
            return u;
        });
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-token-123");

        AuthResponse response = authService.register(request);

        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPassword()).isEqualTo("$2a$10$hashed");
        assertThat(userCaptor.getValue().getRole()).isEqualTo(User.Role.OPERATOR);
        assertThat(response.token()).isEqualTo("jwt-token-123");
        assertThat(response.role()).isEqualTo(User.Role.OPERATOR);
        assertThat(response.tokenType()).isEqualTo("Bearer");
    }

    @Test
    void registerShouldRespectExplicitCommanderRole() {
        RegisterRequest request = new RegisterRequest(
                "Mario Rossi", "mario@aegis.mil", "Secret123", User.Role.COMMANDER);

        when(userRepository.existsByEmail("mario@aegis.mil")).thenReturn(false);
        when(passwordEncoder.encode("Secret123")).thenReturn("$2a$10$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtService.generateToken(any(User.class))).thenReturn("jwt-cmd");

        AuthResponse response = authService.register(request);

        assertThat(response.role()).isEqualTo(User.Role.COMMANDER);
    }

    @Test
    void registerShouldThrowWhenEmailAlreadyExists() {
        RegisterRequest request = new RegisterRequest("Mario", "dup@aegis.mil", "Secret123", null);
        when(userRepository.existsByEmail("dup@aegis.mil")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Email già registrata");

        verify(userRepository, never()).save(any());
    }

    @Test
    void loginShouldReturnAuthResponseWhenCredentialsAreValid() {
        User user = User.builder()
                .id(10L)
                .fullName("Mario Rossi")
                .email("mario@aegis.mil")
                .password("$2a$10$hashed")
                .role(User.Role.COMMANDER)
                .build();

        when(userRepository.findByEmail("mario@aegis.mil")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Secret123", "$2a$10$hashed")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("jwt-login");

        AuthResponse response = authService.login(new LoginRequest("mario@aegis.mil", "Secret123"));

        assertThat(response.token()).isEqualTo("jwt-login");
        assertThat(response.email()).isEqualTo("mario@aegis.mil");
        assertThat(response.role()).isEqualTo(User.Role.COMMANDER);
    }

    @Test
    void loginShouldThrowBadCredentialsWhenUserNotFound() {
        when(userRepository.findByEmail("missing@aegis.mil")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@aegis.mil", "Secret123")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Credenziali non valide");
    }

    @Test
    void loginShouldThrowBadCredentialsWhenPasswordDoesNotMatch() {
        User user = User.builder()
                .email("mario@aegis.mil")
                .password("$2a$10$hashed")
                .role(User.Role.OPERATOR)
                .build();

        when(userRepository.findByEmail("mario@aegis.mil")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("WrongPass", "$2a$10$hashed")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(new LoginRequest("mario@aegis.mil", "WrongPass")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Credenziali non valide");
    }
}