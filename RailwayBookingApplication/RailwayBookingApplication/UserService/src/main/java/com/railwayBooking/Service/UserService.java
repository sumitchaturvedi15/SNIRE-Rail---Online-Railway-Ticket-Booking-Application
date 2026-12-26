package com.railwayBooking.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.railwayBooking.Component.User;
import com.railwayBooking.DTO.ProfileUpdateRequest;
import com.railwayBooking.Exception.UserNotFoundException;
import com.railwayBooking.Repository.UserRepository;

@Service
public class UserService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{3,30}$");
    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z .'-]{0,39}$");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Pattern PHONE_PATTERN = Pattern.compile("^[6-9]\\d{9}$");
    private static final Pattern PLACE_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z .'-]{1,49}$");

    private final PasswordEncoder passwordEncoder;
    private final UserRepository userRepository;

    public UserService(PasswordEncoder passwordEncoder, UserRepository userRepository) {
        this.passwordEncoder = passwordEncoder;
        this.userRepository = userRepository;
    }

    public User saveUser(User user) {
        if (user == null) {
            throw new IllegalArgumentException("User details are required");
        }

        String cleanFirstName = validatePersonName(user.getFirstName(), "First name", 2);
        String cleanLastName = validatePersonName(user.getLastName(), "Last name", 1);
        LocalDate validDob = validateDob(user.getDob());
        String cleanGender = normalizeGender(user.getGender());
        String cleanPhone = validatePhoneNumber(user.getPhoneNumber());

        String cleanUsername = user.getUserName() != null ? user.getUserName().trim() : "";
        if (!USERNAME_PATTERN.matcher(cleanUsername).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 3-30 characters and contain only letters, numbers, '.', '_' or '-'");
        }

        String cleanEmail = user.getEmail() != null ? user.getEmail().trim() : "";
        if (!EMAIL_PATTERN.matcher(cleanEmail).matches()) {
            throw new IllegalArgumentException("A valid email address is required");
        }

        if (user.getPassword() == null || user.getPassword().trim().length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters");
        }

        String cleanCity = validateOptionalPlace(user.getCity(), "City");
        String cleanState = validateOptionalPlace(user.getState(), "State");

        if (userRepository.findFirstByUserNameIgnoreCase(cleanUsername).isPresent()) {
            throw new IllegalArgumentException("Username is already taken: " + cleanUsername);
        }
        if (userRepository.findFirstByEmailIgnoreCase(cleanEmail).isPresent()) {
            throw new IllegalArgumentException("Email is already registered: " + cleanEmail);
        }

        user.setUserName(cleanUsername);
        user.setEmail(cleanEmail);
        user.setFirstName(cleanFirstName);
        user.setLastName(cleanLastName);
        user.setDob(validDob);
        user.setGender(cleanGender);
        user.setPhoneNumber(cleanPhone);
        user.setCity(cleanCity);
        user.setState(cleanState);
        if (user.getCreatedAt() == null) {
            user.setCreatedAt(LocalDateTime.now());
        }

        String rawRole = (user.getRole() == null || user.getRole().trim().isEmpty())
                ? "USER"
                : user.getRole().trim().toUpperCase();
        if (rawRole.startsWith("ROLE_")) {
            rawRole = rawRole.substring(5);
        }
        if (!"USER".equals(rawRole) && !"ADMIN".equals(rawRole)) {
            throw new IllegalArgumentException("Invalid role: " + user.getRole());
        }
        user.setRole(rawRole);
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        return userRepository.save(user);
    }

    public User updateProfile(String username, ProfileUpdateRequest update) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Authenticated username is required");
        }
        if (update == null) {
            throw new IllegalArgumentException("Profile update payload is required");
        }

        User existing = getUser(username);
        if (existing == null) {
            throw new UserNotFoundException("User not found: " + username);
        }

        existing.setFirstName(validatePersonName(update.getFirstName(), "First name", 2));
        existing.setLastName(validatePersonName(update.getLastName(), "Last name", 1));
        existing.setDob(validateDob(update.getDob()));
        existing.setGender(normalizeGender(update.getGender()));
        existing.setPhoneNumber(validatePhoneNumber(update.getPhoneNumber()));
        existing.setCity(validateOptionalPlace(update.getCity(), "City"));
        existing.setState(validateOptionalPlace(update.getState(), "State"));

        if (update.getEmail() != null && !update.getEmail().isBlank()) {
            String cleanEmail = update.getEmail().trim();
            if (!EMAIL_PATTERN.matcher(cleanEmail).matches()) {
                throw new IllegalArgumentException("A valid email address is required");
            }
            userRepository.findFirstByEmailIgnoreCase(cleanEmail).ifPresent(found -> {
                if (found.getId() != null && !found.getId().equals(existing.getId())) {
                    throw new IllegalArgumentException("Email is already registered: " + cleanEmail);
                }
            });
            existing.setEmail(cleanEmail);
        }

        return userRepository.save(existing);
    }

    public User getUserByEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email is required");
        }
        return userRepository.findFirstByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + email));
    }

    public User getUser(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String trimmed = input.trim();
        return userRepository.findFirstByEmailIgnoreCase(trimmed)
                .orElseGet(() -> userRepository.findFirstByUserNameIgnoreCase(trimmed).orElse(null));
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public User getUserById(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new UserNotFoundException("User not found with id: " + id));
    }

    private String validatePersonName(String raw, String label, int minLen) {
        String clean = raw != null ? raw.trim().replaceAll("\\s+", " ") : "";
        if (clean.length() < minLen) {
            throw new IllegalArgumentException(label + " must be at least " + minLen + " character(s)");
        }
        if (!NAME_PATTERN.matcher(clean).matches()) {
            throw new IllegalArgumentException(
                    label + " must contain only letters, spaces, dots, hyphens, or apostrophes");
        }
        return clean;
    }

    private LocalDate validateDob(LocalDate dob) {
        if (dob == null) {
            throw new IllegalArgumentException("Date of birth is required");
        }
        LocalDate today = LocalDate.now();
        if (!dob.isBefore(today)) {
            throw new IllegalArgumentException("Date of birth must be in the past");
        }
        int age = Period.between(dob, today).getYears();
        if (age < 18 || age > 120) {
            throw new IllegalArgumentException("Account holder must be between 18 and 120 years old");
        }
        return dob;
    }

    private String validatePhoneNumber(String phone) {
        String clean = phone != null ? phone.trim() : "";
        if (!PHONE_PATTERN.matcher(clean).matches()) {
            throw new IllegalArgumentException("Mobile number must be a valid 10-digit Indian number starting with 6-9");
        }
        return clean;
    }

    private String normalizeGender(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Gender is required (M, F, or O)");
        }
        String g = raw.trim().toUpperCase();
        if ("M".equals(g) || "MALE".equals(g)) return "M";
        if ("F".equals(g) || "FEMALE".equals(g)) return "F";
        if ("O".equals(g) || "OTHER".equals(g)) return "O";
        throw new IllegalArgumentException("Gender must be Male (M), Female (F), or Other (O)");
    }

    private String validateOptionalPlace(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String clean = raw.trim().replaceAll("\\s+", " ");
        if (!PLACE_PATTERN.matcher(clean).matches()) {
            throw new IllegalArgumentException(label + " must contain only letters and valid punctuation (2-50 chars)");
        }
        return clean;
    }
}
