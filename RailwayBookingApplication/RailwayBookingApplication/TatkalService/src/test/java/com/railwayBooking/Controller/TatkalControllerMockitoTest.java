package com.railwayBooking.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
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

import com.railwayBooking.DTO.TatkalBookingRequest;
import com.railwayBooking.DTO.TatkalWindowStatusDTO;
import com.railwayBooking.Entity.TatkalReservation;
import com.railwayBooking.Service.TatkalService;

@ExtendWith(MockitoExtension.class)
class TatkalControllerMockitoTest {

    @Mock
    private TatkalService tatkalService;

    @InjectMocks
    private TatkalController tatkalController;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should check window status, book Tatkal, fetch user bookings, and cancel via Mockito")
    void testTatkalControllerWithMockito() {
        LocalDate date = LocalDate.of(2026, 12, 10);
        TatkalWindowStatusDTO ws = new TatkalWindowStatusDTO();
        ws.setOpen(true);
        ws.setStatusLabel("OPEN");

        TatkalReservation res = new TatkalReservation();
        res.setTatkalId(77L);
        res.setPnrNumber("TKL770011");
        res.setTrainNumber("12951");

        TatkalBookingRequest req = new TatkalBookingRequest();
        req.setTrainNumber("12951");
        req.setJourneyDate(date);

        when(tatkalService.getWindowStatus("12951", date, "3A")).thenReturn(ws);
        when(tatkalService.bookTatkal(req)).thenReturn(res);
        when(tatkalService.getMyTatkal("vikram")).thenReturn(List.of(res));
        when(tatkalService.confirmTatkal(77L)).thenReturn("Tatkal Reservation Confirmed Successfully");
        when(tatkalService.cancelTatkal(77L)).thenReturn("Tatkal Reservation Cancelled Successfully");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("vikram", null));

        assertTrue(tatkalController.getWindowStatus("12951", date, "3A").isOpen());
        assertEquals("TKL770011", tatkalController.bookTatkal(req).getPnrNumber());
        assertEquals(1, tatkalController.getMyTatkal().size());
        assertEquals("Tatkal Reservation Confirmed Successfully", tatkalController.confirmTatkal(77L));
        assertEquals("Tatkal Reservation Cancelled Successfully", tatkalController.cancelTatkal(77L));

        verify(tatkalService, times(1)).bookTatkal(any(TatkalBookingRequest.class));
        verify(tatkalService, times(1)).cancelTatkal(77L);
    }
}
