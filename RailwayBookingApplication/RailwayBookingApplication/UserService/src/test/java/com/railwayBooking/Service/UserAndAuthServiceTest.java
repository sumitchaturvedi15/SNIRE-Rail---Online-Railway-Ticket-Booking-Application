package com.railwayBooking.Service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.railwayBooking.Component.SavedPassenger;
import com.railwayBooking.Component.User;
import com.railwayBooking.DTO.LoginRequest;
import com.railwayBooking.DTO.ProfileUpdateRequest;
import com.railwayBooking.Exception.UserNotFoundException;
import com.railwayBooking.Repository.SavedPassengerRepository;
import com.railwayBooking.Repository.UserRepository;
import com.railwayBooking.Security.JwtTokenService;

@ExtendWith(MockitoExtension.class)
class UserAndAuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private SavedPassengerRepository savedPassengerRepository;

    private PasswordEncoder passwordEncoder;
    private JwtTokenService jwtTokenService;
    private UserService userService;
    private AuthService authService;
    private SavedPassengerService savedPassengerService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        jwtTokenService = new JwtTokenService();
        ReflectionTestUtils.setField(jwtTokenService, "jwtSecret",
                "unit-test-only-jwt-signing-secret-must-be-at-least-32-bytes-long");
        ReflectionTestUtils.setField(jwtTokenService, "expiryMillis", 3600000L);

        userService = new UserService(passwordEncoder, userRepository);
        authService = new AuthService(userService, jwtTokenService, passwordEncoder);
        savedPassengerService = new SavedPassengerService(savedPassengerRepository);
    }

    private User buildValidUser() {
        User u = new User();
        u.setFirstName("Rahul");
        u.setLastName("Sharma");
        u.setUserName("rahul_sharma");
        u.setEmail("rahul@snire.in");
        u.setPhoneNumber("9876543210");
        u.setDob(LocalDate.of(1998, 5, 14));
        u.setGender("M");
        u.setCity("Bengaluru");
        u.setState("Karnataka");
        u.setPassword("railpass123");
        u.setRole("USER");
        return u;
    }

    @Test
    @DisplayName("Should register user with personal details, BCrypt password, and issue valid JWT")
    void testRegisterAndLogin() {
        User rawUser = buildValidUser();

        when(userRepository.findFirstByUserNameIgnoreCase("rahul_sharma")).thenReturn(Optional.empty());
        when(userRepository.findFirstByEmailIgnoreCase("rahul@snire.in")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User saved = userService.saveUser(rawUser);
        assertEquals("rahul_sharma", saved.getUserName());
        assertEquals("Rahul", saved.getFirstName());
        assertEquals("Sharma", saved.getLastName());
        assertEquals("9876543210", saved.getPhoneNumber());
        assertEquals("USER", saved.getRole());
        assertNotEquals("railpass123", saved.getPassword());
        assertTrue(passwordEncoder.matches("railpass123", saved.getPassword()));

        when(userRepository.findFirstByEmailIgnoreCase("rahul_sharma")).thenReturn(Optional.empty());
        when(userRepository.findFirstByUserNameIgnoreCase("rahul_sharma")).thenReturn(Optional.of(saved));

        String jwt = authService.login(new LoginRequest("rahul_sharma", "railpass123"));
        assertNotNull(jwt);
        assertTrue(jwtTokenService.validateToken(jwt));
        assertEquals("rahul_sharma", jwtTokenService.getUserName(jwt));
        assertEquals("USER", jwtTokenService.getRole(jwt));
    }

    @Test
    @DisplayName("Should reject invalid first/last names, underage DOB, and invalid mobile numbers")
    void testRegistrationValidations() {
        User badFirst = buildValidUser();
        badFirst.setFirstName("Rahul123");
        assertThrows(IllegalArgumentException.class, () -> userService.saveUser(badFirst));

        User badLast = buildValidUser();
        badLast.setLastName("99@");
        assertThrows(IllegalArgumentException.class, () -> userService.saveUser(badLast));

        User underage = buildValidUser();
        underage.setDob(LocalDate.now().minusYears(15));
        assertThrows(IllegalArgumentException.class, () -> userService.saveUser(underage));

        User badPhone = buildValidUser();
        badPhone.setPhoneNumber("12345");
        assertThrows(IllegalArgumentException.class, () -> userService.saveUser(badPhone));

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should update authenticated user profile details with validations")
    void testUpdateProfile() {
        User existing = buildValidUser();
        existing.setId(42L);
        when(userRepository.findFirstByEmailIgnoreCase("rahul_sharma")).thenReturn(Optional.empty());
        when(userRepository.findFirstByUserNameIgnoreCase("rahul_sharma")).thenReturn(Optional.of(existing));
        when(userRepository.findFirstByEmailIgnoreCase("rahul.new@snire.in")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        ProfileUpdateRequest req = new ProfileUpdateRequest();
        req.setFirstName("Rahul Dev");
        req.setLastName("Sharma");
        req.setDob(LocalDate.of(1998, 5, 14));
        req.setGender("M");
        req.setPhoneNumber("9123456789");
        req.setCity("Pune");
        req.setState("Maharashtra");
        req.setEmail("rahul.new@snire.in");

        User updated = userService.updateProfile("rahul_sharma", req);
        assertEquals("Rahul Dev", updated.getFirstName());
        assertEquals("9123456789", updated.getPhoneNumber());
        assertEquals("Pune", updated.getCity());
        assertEquals("rahul.new@snire.in", updated.getEmail());
    }

    @Test
    @DisplayName("Should throw BadCredentialsException on invalid password")
    void testInvalidPassword() {
        User existing = new User();
        existing.setUserName("rahul");
        existing.setPassword(passwordEncoder.encode("correct"));
        existing.setRole("USER");

        when(userRepository.findFirstByEmailIgnoreCase("rahul")).thenReturn(Optional.empty());
        when(userRepository.findFirstByUserNameIgnoreCase("rahul")).thenReturn(Optional.of(existing));

        assertThrows(BadCredentialsException.class,
                () -> authService.login(new LoginRequest("rahul", "wrong")));
    }

    @Test
    @DisplayName("Should save passenger in Master List, validate name, and default senior to LOWER berth")
    void testSavedPassengerMasterList() {
        SavedPassenger invalid = new SavedPassenger();
        invalid.setPassengerName("Suresh99");
        invalid.setAge(35);
        invalid.setGender("M");
        assertThrows(IllegalArgumentException.class, () -> savedPassengerService.addForUser("rahul", invalid));

        SavedPassenger p = new SavedPassenger();
        p.setPassengerName("Suresh Verma");
        p.setAge(65);
        p.setGender("Male");
        p.setIdType("aadhaar");
        p.setIdLast4("123456789012");

        when(savedPassengerRepository.countByOwnerUsernameIgnoreCase("rahul")).thenReturn(0L);
        when(savedPassengerRepository.save(any(SavedPassenger.class))).thenAnswer(inv -> inv.getArgument(0));

        SavedPassenger saved = savedPassengerService.addForUser("rahul", p);
        assertEquals("rahul", saved.getOwnerUsername());
        assertEquals("M", saved.getGender());
        assertEquals("LOWER", saved.getBerthPreference());
        assertEquals("AADHAAR", saved.getIdType());
        assertEquals("9012", saved.getIdLast4());

        when(savedPassengerRepository.findByOwnerUsernameIgnoreCaseOrderByIdAsc("rahul"))
                .thenReturn(List.of(saved));
        assertEquals(1, savedPassengerService.listForUser("rahul").size());

        when(savedPassengerRepository.findByIdAndOwnerUsernameIgnoreCase(99L, "rahul"))
                .thenReturn(Optional.empty());
        assertThrows(UserNotFoundException.class, () -> savedPassengerService.deleteForUser("rahul", 99L));
    }
}
