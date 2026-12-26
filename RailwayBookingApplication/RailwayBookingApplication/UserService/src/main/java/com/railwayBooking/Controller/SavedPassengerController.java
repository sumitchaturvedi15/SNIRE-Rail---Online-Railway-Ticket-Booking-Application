package com.railwayBooking.Controller;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railwayBooking.Component.SavedPassenger;
import com.railwayBooking.Service.SavedPassengerService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/user/passengers")
public class SavedPassengerController {

    private final SavedPassengerService savedPassengerService;

    public SavedPassengerController(SavedPassengerService savedPassengerService) {
        this.savedPassengerService = savedPassengerService;
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping
    public List<SavedPassenger> listSavedPassengers() {
        return savedPassengerService.listForUser(currentUsername());
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @PostMapping
    public SavedPassenger addSavedPassenger(@Valid @RequestBody SavedPassenger passenger) {
        return savedPassengerService.addForUser(currentUsername(), passenger);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @DeleteMapping("/{id}")
    public String deleteSavedPassenger(@PathVariable("id") Long id) {
        savedPassengerService.deleteForUser(currentUsername(), id);
        return "Saved passenger removed";
    }

    private String currentUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null || auth.getName().isBlank()) {
            throw new IllegalArgumentException("Not authenticated");
        }
        return auth.getName();
    }
}
