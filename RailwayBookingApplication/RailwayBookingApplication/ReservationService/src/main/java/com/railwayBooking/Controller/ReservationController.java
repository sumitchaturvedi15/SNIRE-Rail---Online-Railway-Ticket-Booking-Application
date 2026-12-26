package com.railwayBooking.Controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import com.railwayBooking.DTO.CoachMapDTO;
import com.railwayBooking.DTO.TrainDTO;
import com.railwayBooking.Entity.Reservation;
import com.railwayBooking.Service.ReservationService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/reservation")
public class ReservationController {

    @Autowired
    private ReservationService reservationService;

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @PostMapping("/book")
    public Reservation bookTicket(@Valid @RequestBody Reservation reservation) {
        return reservationService.bookTicket(reservation);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/all")
    public List<Reservation> getAllReservations() {
        return reservationService.getAllReservations();
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/my")
    public List<Reservation> getMyReservations() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String username = auth != null ? auth.getName() : "";
        return reservationService.getMyReservations(username);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/{id}")
    public Reservation getReservation(@PathVariable("id") Long id) {
        return reservationService.getReservationById(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/pnr/{pnr}")
    public Reservation getReservationByPnr(@PathVariable("pnr") String pnr) {
        return reservationService.getReservationByPnr(pnr);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @PutMapping("/cancel/{id}")
    public String cancelReservation(@PathVariable("id") Long id) {
        return reservationService.cancelReservation(id);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/berths/{trainNumber}/{journeyDate}/{coachClass}")
    public List<String> getOccupiedBerths(
            @PathVariable("trainNumber") String trainNumber,
            @PathVariable("journeyDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate,
            @PathVariable("coachClass") String coachClass) {
        return reservationService.getOccupiedBerths(trainNumber, journeyDate, coachClass);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/coach-map/{trainNumber}/{journeyDate}/{coachClass}")
    public CoachMapDTO getCoachMap(
            @PathVariable("trainNumber") String trainNumber,
            @PathVariable("journeyDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate,
            @PathVariable("coachClass") String coachClass) {
        return reservationService.getCoachMap(trainNumber, journeyDate, coachClass);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/waitlist/{trainNumber}/{journeyDate}")
    public Map<String, Object> getQueueStats(
            @PathVariable("trainNumber") String trainNumber,
            @PathVariable("journeyDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate) {
        return reservationService.getQueueStats(trainNumber, journeyDate);
    }

    @GetMapping("/test/{trainNumber}")
    public TrainDTO testTrain(@PathVariable("trainNumber") String trainNumber) {
        return reservationService.testTrain(trainNumber);
    }

    @PutMapping("/confirm/{reservationId}")
    public String confirmReservation(@PathVariable("reservationId") Long reservationId) {
        return reservationService.confirmReservation(reservationId);
    }
}
