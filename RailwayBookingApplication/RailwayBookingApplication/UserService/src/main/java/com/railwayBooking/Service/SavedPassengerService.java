package com.railwayBooking.Service;

import java.util.List;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.Component.SavedPassenger;
import com.railwayBooking.Exception.UserNotFoundException;
import com.railwayBooking.Repository.SavedPassengerRepository;

@Service
public class SavedPassengerService {

    private static final int MAX_PASSENGERS_PER_USER = 12;
    private static final Pattern PASSENGER_NAME_PATTERN = Pattern.compile("^[A-Za-z][A-Za-z .'-]{1,49}$");
    private static final Pattern ID_LAST4_PATTERN = Pattern.compile("^[A-Za-z0-9]{4}$");

    private final SavedPassengerRepository repository;

    public SavedPassengerService(SavedPassengerRepository repository) {
        this.repository = repository;
    }

    public List<SavedPassenger> listForUser(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Authenticated username is required");
        }
        return repository.findByOwnerUsernameIgnoreCaseOrderByIdAsc(username.trim());
    }

    @Transactional
    public SavedPassenger addForUser(String username, SavedPassenger passenger) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Authenticated username is required");
        }
        String cleanName = passenger != null && passenger.getPassengerName() != null
                ? passenger.getPassengerName().trim().replaceAll("\\s+", " ")
                : "";
        if (!PASSENGER_NAME_PATTERN.matcher(cleanName).matches()) {
            throw new IllegalArgumentException(
                    "Passenger name must be 2-50 characters and contain only letters, spaces, dots, hyphens, or apostrophes");
        }
        if (passenger.getAge() == null || passenger.getAge() < 1 || passenger.getAge() > 120) {
            throw new IllegalArgumentException("Passenger age must be between 1 and 120");
        }
        String cleanOwner = username.trim();
        if (repository.countByOwnerUsernameIgnoreCase(cleanOwner) >= MAX_PASSENGERS_PER_USER) {
            throw new IllegalArgumentException("Master List limit reached (maximum " + MAX_PASSENGERS_PER_USER + " saved passengers)");
        }

        passenger.setId(null);
        passenger.setOwnerUsername(cleanOwner);
        passenger.setPassengerName(cleanName);
        passenger.setGender(normalizeGender(passenger.getGender()));
        passenger.setBerthPreference(
                passenger.getBerthPreference() != null && !passenger.getBerthPreference().isBlank()
                        ? passenger.getBerthPreference().trim().toUpperCase()
                        : (passenger.getAge() >= 60 ? "LOWER" : "NO_PREF"));
        if (passenger.getIdType() != null) {
            passenger.setIdType(passenger.getIdType().trim().toUpperCase());
        }
        if (passenger.getIdLast4() != null && !passenger.getIdLast4().isBlank()) {
            String digits = passenger.getIdLast4().replaceAll("[^0-9A-Za-z]", "");
            String last4 = digits.length() > 4 ? digits.substring(digits.length() - 4) : digits;
            if (!ID_LAST4_PATTERN.matcher(last4).matches()) {
                throw new IllegalArgumentException("ID last 4 characters must be exactly 4 letters or digits");
            }
            passenger.setIdLast4(last4);
        } else {
            passenger.setIdLast4(null);
        }
        return repository.save(passenger);
    }

    @Transactional
    public void deleteForUser(String username, Long id) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Authenticated username is required");
        }
        SavedPassenger existing = repository.findByIdAndOwnerUsernameIgnoreCase(id, username.trim())
                .orElseThrow(() -> new UserNotFoundException("Saved passenger not found with id: " + id));
        repository.delete(existing);
    }

    private String normalizeGender(String raw) {
        if (raw == null || raw.isBlank()) {
            return "M";
        }
        String g = raw.trim().toUpperCase();
        if (g.startsWith("F")) return "F";
        if (g.startsWith("O") || g.startsWith("T")) return "O";
        return "M";
    }
}
