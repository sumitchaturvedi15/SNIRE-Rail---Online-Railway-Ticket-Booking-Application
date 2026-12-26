package com.railwayBooking.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import com.railwayBooking.DTO.CoachMapDTO;
import com.railwayBooking.Entity.Reservation;
import com.railwayBooking.Service.ReservationService;

@ExtendWith(MockitoExtension.class)
class ReservationControllerMockitoTest {

    @Mock
    private ReservationService reservationService;

    @InjectMocks
    private ReservationController reservationController;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should book, list, look up by PNR, and cancel via mocked ReservationService")
    void testReservationControllerWithMockito() {
        Reservation r = new Reservation();
        r.setReservationId(11L);
        r.setTrainNumber("12951");
        r.setPassengerName("Ananya Rao");
        r.setSeatsBooked(2);
        r.setPnrNumber("PNR991122");

        when(reservationService.bookTicket(any(Reservation.class))).thenReturn(r);
        when(reservationService.getMyReservations("ananya")).thenReturn(List.of(r));
        when(reservationService.getReservationByPnr("PNR991122")).thenReturn(r);
        when(reservationService.cancelReservation(11L)).thenReturn("Reservation Cancelled Successfully");
        when(reservationService.getCoachMap("12951", LocalDate.of(2026, 12, 10), "3A"))
                .thenReturn(new CoachMapDTO());

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("ananya", null));

        assertEquals("PNR991122", reservationController.bookTicket(r).getPnrNumber());
        assertEquals(1, reservationController.getMyReservations().size());
        assertEquals(11L, reservationController.getReservationByPnr("PNR991122").getReservationId());
        assertEquals("Reservation Cancelled Successfully", reservationController.cancelReservation(11L));
        reservationController.getCoachMap("12951", LocalDate.of(2026, 12, 10), "3A");

        verify(reservationService, times(1)).bookTicket(r);
        verify(reservationService, times(1)).cancelReservation(11L);
    }
}
