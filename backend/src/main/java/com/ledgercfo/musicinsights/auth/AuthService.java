package com.ledgercfo.musicinsights.auth;

import com.ledgercfo.musicinsights.auth.dto.AuthDtos.AuthResponse;
import com.ledgercfo.musicinsights.auth.dto.AuthDtos.LoginRequest;
import com.ledgercfo.musicinsights.auth.dto.AuthDtos.RegisterRequest;
import com.ledgercfo.musicinsights.auth.dto.AuthDtos.UserResponse;
import com.ledgercfo.musicinsights.common.ApiException;
import com.ledgercfo.musicinsights.user.User;
import com.ledgercfo.musicinsights.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normaliseEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ApiException.Conflict("An account with this email already exists");
        }

        User user = userRepository.save(new User(
                email,
                passwordEncoder.encode(request.password()),
                request.displayName().trim()));

        return buildResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String email = normaliseEmail(request.email());

        /*
         * Deliberately identical error for "no such user" and "wrong password" so the
         * endpoint cannot be used to enumerate which emails have accounts.
         */
        User user = userRepository.findByEmail(email)
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException.Unauthorized("Invalid email or password"));

        return buildResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(Long userId) {
        return userRepository.findById(userId)
                .map(u -> new UserResponse(u.getId(), u.getEmail(), u.getDisplayName()))
                .orElseThrow(() -> new ApiException.NotFound("User not found"));
    }

    private AuthResponse buildResponse(User user) {
        return new AuthResponse(
                jwtService.generateToken(user),
                "Bearer",
                jwtService.getExpirationSeconds(),
                new UserResponse(user.getId(), user.getEmail(), user.getDisplayName()));
    }

    private static String normaliseEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
