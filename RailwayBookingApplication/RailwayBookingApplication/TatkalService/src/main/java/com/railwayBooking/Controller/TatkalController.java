package com.railwayBooking.Controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import com.railwayBooking.DTO.TatkalBookingRequest;
import com.railwayBooking.DTO.TatkalWindowStatusDTO;
import com.railwayBooking.Entity.TatkalReservation;
import com.railwayBooking.Service.TatkalService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/tatkal")
public class TatkalController {

    @Autowired
    private TatkalService tatkalService;

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @PostMapping("/book")
    public TatkalReservation bookTatkal(@Valid @RequestBody TatkalBookingRequest request) {
        return tatkalService.bookTatkal(request);
    }

    @GetMapping("/window-status")
    public TatkalWindowStatusDTO getWindowStatus(
            @RequestParam("trainNumber") String trainNumber,
            @RequestParam("journeyDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate,
            @RequestParam(value = "coachClass", defaultValue = "SL") String coachClass) {
        return tatkalService.getWindowStatus(trainNumber, journeyDate, coachClass);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/all")
    public List<TatkalReservation> getAllTatkal() {
        return tatkalService.getAllTatkal();
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/my")
    public List<TatkalReservation> getMyTatkal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth != null ? auth.getName() : "";
        return tatkalService.getMyTatkal(username);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/{id}")
    public TatkalReservation getById(@PathVariable("id") Long id) {
        return tatkalService.getById(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/pnr/{pnr}")
    public TatkalReservation getByPnr(@PathVariable("pnr") String pnr) {
        return tatkalService.getByPnr(pnr);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @PutMapping("/cancel/{id}")
    public String cancelTatkal(@PathVariable("id") Long id) {
        return tatkalService.cancelTatkal(id);
    }

    @PutMapping("/confirm/{id}")
    public String confirmTatkal(@PathVariable("id") Long id) {
        return tatkalService.confirmTatkal(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/train/{trainNumber}/{journeyDate}")
    public List<TatkalReservation> getForTrainDate(
            @PathVariable("trainNumber") String trainNumber,
            @PathVariable("journeyDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate) {
        return tatkalService.getForTrainDate(trainNumber, journeyDate);
    }
}
