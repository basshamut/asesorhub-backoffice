package com.asesorhub.controller;

import com.asesorhub.controller.handler.GeneralControllerExceptionHandler;
import com.asesorhub.service.user.AccountService;
import com.asesorhub.service.user.JwtService;
import com.asesorhub.service.user.LoginAttemptService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AccountControllerLoginTest {

    private AuthenticationManager authenticationManager;
    private JwtService jwtService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        authenticationManager = mock(AuthenticationManager.class);
        jwtService = mock(JwtService.class);
        AccountService accountService = mock(AccountService.class);
        LoginAttemptService loginAttemptService = new LoginAttemptService();

        AccountController controller = new AccountController(
                authenticationManager,
                jwtService,
                accountService,
                loginAttemptService
        );

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GeneralControllerExceptionHandler())
                .build();
    }

    @Test
    void returns401ForFirstFourFailuresThen429WithRetryAfterOnFifthAndSixth() throws Exception {
        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Invalid username or password"));

        String payload = "{\"username\":\"user@example.com\",\"password\":\"d3Jvbmc=\"}";

        for (int i = 1; i <= 4; i++) {
            mockMvc.perform(post("/api/v1/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .header("X-Forwarded-For", "198.51.100.42")
                            .content(payload))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Invalid username or password"));
        }

        // 5th failed attempt triggers 15-minute lockout
        mockMvc.perform(post("/api/v1/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "198.51.100.42")
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        // 6th attempt is rejected before touching AuthenticationManager
        mockMvc.perform(post("/api/v1/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "198.51.100.42")
                        .content(payload))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));

        verify(authenticationManager, times(5)).authenticate(any());
    }

    @Test
    void returnsBearerTokenOnValidLogin() throws Exception {
        var auth = new UsernamePasswordAuthenticationToken(
                "user@example.com",
                "encoded",
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(jwtService.generateToken(auth)).thenReturn("jwt-token-123");

        String payload = "{\"username\":\"user@example.com\",\"password\":\"c2VjcmV0\"}";

        mockMvc.perform(post("/api/v1/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("Bearer"))
                .andExpect(jsonPath("$.token").value("jwt-token-123"));
    }
}
