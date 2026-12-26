package com.railwayBooking.Service;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.railwayBooking.Component.User;
import com.railwayBooking.DTO.LoginRequest;
import com.railwayBooking.Security.JwtTokenService;

/**
 * Authenticates users directly against UserRepository and issues JWT tokens.
 * Merged from the standalone AuthService to eliminate an extra network hop on login.
 */
@Service
public class AuthService {

    private final UserService userService;
    private final JwtTokenService jwtTokenService;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            UserService userService,
            JwtTokenService jwtTokenService,
            PasswordEncoder passwordEncoder) {
        this.userService = userService;
        this.jwtTokenService = jwtTokenService;
        this.passwordEncoder = passwordEncoder;
    }

    public String login(LoginRequest request) {
        if (request == null
                || request.getUserNameEmail() == null
                || request.getUserNameEmail().isBlank()
                || request.getPassword() == null
                || request.getPassword().isBlank()) {
            throw new IllegalArgumentException("Username/email and password are required");
        }

        String identifier = request.getUserNameEmail().trim();
        User user = userService.getUser(identifier);
        if (user == null) {
            throw new BadCredentialsException("User not found!");
        }
        if (user.getPassword() == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BadCredentialsException("Invalid Password!");
        }

        String role = (user.getRole() != null && !user.getRole().isBlank()) ? user.getRole() : "USER";
        return jwtTokenService.generateToken(user.getUserName(), role);
    }
}
