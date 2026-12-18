package com.asesorhub.config.security.provider;

import com.asesorhub.service.user.AccountService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

@Component
public class CustomAuthenticationProvider implements AuthenticationProvider {

    private static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password";

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AccountService accountService;

    @Override
    public Authentication authenticate(Authentication authentication) {
        final String username = authentication.getName();
        final Object rawCredentials = authentication.getCredentials();

        if (username == null || username.isBlank() || !(rawCredentials instanceof String credentials) || credentials.isBlank()) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        final String apiPass;
        try {
            apiPass = new String(Base64.getDecoder().decode(credentials), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        var user = accountService.loadUserByUsername(username);
        if (user == null) {
            throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
        }

        var dbPass = user.getPassword();
        if (username.equals(user.getUsername()) && passwordEncoder.matches(apiPass, dbPass)) {
            final List<GrantedAuthority> authorities = new ArrayList<>();
            user.getAuthorities().forEach(authority -> authorities.add(new SimpleGrantedAuthority(authority)));
            return new UsernamePasswordAuthenticationToken(user.getUsername(), user.getPassword(), authorities);
        }

        throw new BadCredentialsException(INVALID_CREDENTIALS_MESSAGE);
    }

    @Override
    public boolean supports(Class<?> aClass) {
        return true;
    }

}
