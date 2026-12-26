package com.railwayBooking.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railwayBooking.Component.User;
import com.railwayBooking.DTO.LoginRequest;
import com.railwayBooking.DTO.ProfileUpdateRequest;
import com.railwayBooking.Service.AuthService;
import com.railwayBooking.Service.UserService;

@ExtendWith(MockitoExtension.class)
class UserControllerMockitoTest {

    @Mock
    private UserService userService;

    @Mock
    private AuthService authService;

    @InjectMocks
    private UserController userController;

    @InjectMocks
    private AuthController authController;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should delegate registration, profile fetch/update, and login via Mockito")
    void testUserAndAuthControllers() {
        User u = new User();
        u.setId(1L);
        u.setUserName("priya");
        u.setFirstName("Priya");
        u.setLastName("Nair");
        u.setDob(LocalDate.of(1996, 8, 20));
        u.setRole("USER");

        when(userService.saveUser(any(User.class))).thenReturn(u);
        when(userService.getUser("priya")).thenReturn(u);
        when(userService.getAllUsers()).thenReturn(List.of(u));
        when(authService.login(any(LoginRequest.class))).thenReturn("jwt-token");

        User created = userController.registerUser(u);
        assertEquals("priya", created.getUserName());
        assertEquals("jwt-token", authController.login(new LoginRequest("priya", "pass123")));

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("priya", null));

        User profile = userController.getProfile();
        assertNotNull(profile);
        assertEquals("Priya", profile.getFirstName());

        ProfileUpdateRequest req = new ProfileUpdateRequest();
        req.setFirstName("Priya");
        req.setLastName("Menon");
        when(userService.updateProfile("priya", req)).thenReturn(u);
        userController.updateProfile(req);

        assertEquals(1, userController.getAllUsers().size());
        verify(userService, times(1)).saveUser(u);
        verify(userService, times(1)).updateProfile("priya", req);
    }
}
