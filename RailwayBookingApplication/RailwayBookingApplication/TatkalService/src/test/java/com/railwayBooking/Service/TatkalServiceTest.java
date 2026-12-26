package com.railwayBooking.Service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.TatkalBookingRequest;
import com.railwayBooking.DTO.TatkalWindowStatusDTO;
import com.railwayBooking.DTO.TrainDTO;
import com.railwayBooking.Entity.TatkalReservation;
import com.railwayBooking.Exception.TatkalBookingException;
import com.railwayBooking.Feign.PaymentFeignClient;
import com.railwayBooking.Feign.TrainFeignClient;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Messaging.TatkalEventPublisher;
import com.railwayBooking.Messaging.TatkalPaymentSucceededConsumer;
import com.railwayBooking.Repository.TatkalRepository;

@ExtendWith(MockitoExtension.class)
class TatkalServiceTest {

    @Mock
    private TatkalRepository tatkalRepository;

    @Mock
    private TrainFeignClient trainFeignClient;

    @Mock
    private PaymentFeignClient paymentFeignClient;

    @InjectMocks
    private TatkalService tatkalService;

    private TrainDTO train;
    private LocalDate journeyDate;

    @BeforeEach
    void setUp() {
        journeyDate = LocalDate.of(2026, 12, 10);
        train = new TrainDTO();
        train.setTrainNumber("12951");
        train.setTrainName("Mumbai Rajdhani");
        train.setSource("New Delhi");
        train.setDestination("Mumbai Central");
        train.setDepartureTime("18:00");
        train.setFare(1000.0);
        train.setTatkalQuota(40);
        train.setTatkalAvailable(15);
    }

    private void setClockAt(LocalDateTime ldt) {
        tatkalService.setClock(Clock.fixed(ldt.atZone(ZoneId.systemDefault()).toInstant(), ZoneId.systemDefault()));
    }

    @Test
    @DisplayName("Should enforce IRCTC Tatkal window: AC opens 10 AM, SL opens 11 AM one day prior")
    void testTatkalWindowEnforcement() {
        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(train);

        // 09:55 AM day before -> AC closed
        setClockAt(LocalDateTime.of(2026, 12, 9, 9, 55));
        TatkalWindowStatusDTO acEarly = tatkalService.getWindowStatus("12951", journeyDate, "3A");
        assertFalse(acEarly.isOpen());
        assertEquals("NOT_YET_OPEN", acEarly.getStatusLabel());

        // 10:15 AM day before -> AC open, SL still closed
        setClockAt(LocalDateTime.of(2026, 12, 9, 10, 15));
        TatkalWindowStatusDTO acOpen = tatkalService.getWindowStatus("12951", journeyDate, "3A");
        TatkalWindowStatusDTO slClosed = tatkalService.getWindowStatus("12951", journeyDate, "SL");
        assertTrue(acOpen.isOpen());
        assertFalse(slClosed.isOpen());

        // 15:00 PM on journey date (2h before 18:00 departure) -> closed (< 4h)
        setClockAt(LocalDateTime.of(2026, 12, 10, 15, 0));
        TatkalWindowStatusDTO lateClosed = tatkalService.getWindowStatus("12951", journeyDate, "3A");
        assertFalse(lateClosed.isOpen());
        assertEquals("CLOSED", lateClosed.getStatusLabel());
    }

    @Test
    @DisplayName("Should reject booking outside window unless demoBypassWindow is set, and compute Tatkal surcharge")
    void testBookTatkalWithSurchargeAndBerths() {
        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(train);

        // Outside window at 09:30 AM -> blocked
        setClockAt(LocalDateTime.of(2026, 12, 9, 9, 30));
        TatkalBookingRequest req = new TatkalBookingRequest();
        req.setTrainNumber("12951");
        req.setPassengerName("Vikram");
        req.setPassengerAge(34);
        req.setSeatsBooked(2);
        req.setCoachClass("3A");
        req.setJourneyDate(journeyDate);

        assertThrows(TatkalBookingException.class, () -> tatkalService.bookTatkal(req));

        // Now move clock to 10:05 AM (AC window open)
        setClockAt(LocalDateTime.of(2026, 12, 9, 10, 5));
        when(trainFeignClient.decreaseTatkalSeat("12951", 2)).thenReturn(train);
        when(tatkalRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                anyString(), any(), anyString(), anyList())).thenReturn(List.of());
        when(tatkalRepository.save(any(TatkalReservation.class))).thenAnswer(inv -> {
            TatkalReservation tr = inv.getArgument(0);
            tr.setTatkalId(501L);
            return tr;
        });
        when(paymentFeignClient.createOrder(any(PaymentRequest.class))).thenReturn("{\"id\":\"order_tkl\"}");

        TatkalReservation saved = tatkalService.bookTatkal(req);
        assertTrue(saved.getPnrNumber().startsWith("TKL"));
        assertEquals("PENDING_PAYMENT", saved.getStatus());
        assertEquals("TATKAL", saved.getBookingType());
        assertEquals("B5", saved.getCoachNumber());
        assertEquals(4200.0, saved.getBaseFare());
        assertEquals(800.0, saved.getTatkalSurcharge());
        assertEquals(250.0, saved.getGstAmount());
        assertEquals(30.0, saved.getConvenienceFee());
        assertEquals(5280.0, saved.getTotalFare());
    }

    @Test
    @DisplayName("Should reject more than 4 passengers per Tatkal PNR and restore quota on cancel")
    void testMax4PassengersAndCancel() {
        setClockAt(LocalDateTime.of(2026, 12, 9, 11, 10));

        TatkalBookingRequest overLimit = new TatkalBookingRequest();
        overLimit.setTrainNumber("12951");
        overLimit.setPassengerName("Group");
        overLimit.setSeatsBooked(5);
        overLimit.setCoachClass("SL");
        overLimit.setJourneyDate(journeyDate);

        assertThrows(TatkalBookingException.class, () -> tatkalService.bookTatkal(overLimit));

        TatkalReservation existing = new TatkalReservation();
        existing.setTatkalId(55L);
        existing.setTrainNumber("12951");
        existing.setJourneyDate(journeyDate);
        existing.setCoachClass("SL");
        existing.setSeatsBooked(2);
        existing.setBookingType("TATKAL");
        existing.setStatus("CONFIRMED");

        when(tatkalRepository.findById(55L)).thenReturn(Optional.of(existing));
        when(tatkalRepository.findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                anyString(), any(), anyString(), anyString(), anyList())).thenReturn(List.of());

        String res = tatkalService.cancelTatkal(55L);
        assertEquals("Tatkal Reservation Cancelled Successfully", res);
        assertEquals("CANCELLED", existing.getStatus());
        verify(trainFeignClient, times(1)).increaseTatkalSeat("12951", 2);
    }

    @Test
    @DisplayName("Should support 4-passenger Tatkal group booking and validate passenger names")
    void testMultiPassengerTatkalAndNameValidation() {
        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(train);
        setClockAt(LocalDateTime.of(2026, 12, 9, 10, 15));

        TatkalBookingRequest invalid = new TatkalBookingRequest();
        invalid.setTrainNumber("12951");
        invalid.setCoachClass("3A");
        invalid.setJourneyDate(journeyDate);
        TatkalBookingRequest.PassengerInput bad = new TatkalBookingRequest.PassengerInput();
        bad.setPassengerName("999Invalid");
        bad.setAge(30);
        invalid.setPassengers(List.of(bad));

        assertThrows(IllegalArgumentException.class, () -> tatkalService.bookTatkal(invalid));

        when(trainFeignClient.decreaseTatkalSeat("12951", 4)).thenReturn(train);
        when(tatkalRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                anyString(), any(), anyString(), anyList())).thenReturn(List.of());
        when(tatkalRepository.save(any(TatkalReservation.class))).thenAnswer(inv -> {
            TatkalReservation tr = inv.getArgument(0);
            tr.setTatkalId(601L);
            return tr;
        });

        TatkalBookingRequest group = new TatkalBookingRequest();
        group.setTrainNumber("12951");
        group.setCoachClass("3A");
        group.setJourneyDate(journeyDate);
        List<TatkalBookingRequest.PassengerInput> list = new java.util.ArrayList<>();
        for (String n : List.of("Vikram Rao", "Neha Rao", "Arjun Rao", "Lata Rao")) {
            TatkalBookingRequest.PassengerInput pi = new TatkalBookingRequest.PassengerInput();
            pi.setPassengerName(n);
            pi.setAge(32);
            pi.setGender("M");
            pi.setBerthPreference("LOWER");
            list.add(pi);
        }
        group.setPassengers(list);

        TatkalReservation saved = tatkalService.bookTatkal(group);
        assertEquals(4, saved.getSeatsBooked());
        assertEquals(4, saved.getPassengers().size());
        assertEquals("Vikram Rao", saved.getPassengerName());
    }

    @Test
    @DisplayName("Should apply dynamic segment quote and confirm Tatkal idempotently via RabbitMQ")
    void testTatkalDynamicQuoteAndRabbitMq() {
        TatkalEventPublisher publisher = mock(TatkalEventPublisher.class);
        org.springframework.test.util.ReflectionTestUtils.setField(tatkalService, "tatkalEventPublisher", publisher);

        DynamicFareQuoteDTO quote = new DynamicFareQuoteDTO();
        quote.setBoardingStation("Katni");
        quote.setDestinationStation("Jabalpur (JBP)");
        quote.setClassUnitFare(300.0);
        quote.setTatkalSurchargePerSeat(300.0);
        quote.setDynamicMultiplier(1.3);
        quote.setPricingTier("SURGE");
        quote.setPricingReason("75% occupancy • +30% surge • Segment: Katni -> Jabalpur");

        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(train);
        when(trainFeignClient.getFareQuote(eq("12951"), anyString(), anyString(), eq("3A"), any(), eq(true)))
                .thenReturn(quote);
        when(trainFeignClient.decreaseTatkalSeat("12951", 1)).thenReturn(train);
        when(tatkalRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                anyString(), any(), anyString(), anyList())).thenReturn(List.of());
        when(tatkalRepository.save(any(TatkalReservation.class))).thenAnswer(inv -> {
            TatkalReservation tr = inv.getArgument(0);
            if (tr.getTatkalId() == null) tr.setTatkalId(707L);
            return tr;
        });

        setClockAt(LocalDateTime.of(2026, 12, 9, 10, 15));

        TatkalBookingRequest req = new TatkalBookingRequest();
        req.setTrainNumber("12951");
        req.setPassengerName("Ananya");
        req.setSeatsBooked(1);
        req.setCoachClass("3A");
        req.setBoardingStation("Katni");
        req.setDestinationStation("Jabalpur");
        req.setJourneyDate(journeyDate);

        TatkalReservation saved = tatkalService.bookTatkal(req);
        assertEquals(1.3, saved.getDynamicMultiplier());
        assertEquals(660.0, saved.getTotalFare()); // 300 base + 300 surcharge + 30 gst + 30 conv
        verify(publisher, times(1)).publishTatkalCreated(saved);

        when(tatkalRepository.findById(707L)).thenReturn(Optional.of(saved));
        TatkalPaymentSucceededConsumer consumer = new TatkalPaymentSucceededConsumer();
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "tatkalService", tatkalService);
        RailwayEvent ev = new RailwayEvent();
        ev.setReservationId(707L);
        consumer.onPaymentSucceeded(ev);

        assertEquals("CONFIRMED", saved.getStatus());
        assertEquals("Already Confirmed (CONFIRMED)", tatkalService.confirmTatkal(707L));
        assertEquals("Already Confirmed (CONFIRMED)", tatkalService.confirmTatkalIdempotent(707L));
        verify(publisher, times(1)).publishTatkalConfirmed(saved);

        // Cancelling a confirmed Tatkal upgrades queued TQWL and emits TATKAL_BOOKING_UPGRADED
        TatkalReservation tqwl = new TatkalReservation();
        tqwl.setTatkalId(808L);
        tqwl.setTrainNumber("12951");
        tqwl.setJourneyDate(journeyDate);
        tqwl.setCoachClass("3A");
        tqwl.setSeatsBooked(1);
        tqwl.setBookingType("TATKAL_WAITLIST");
        tqwl.setStatus("WAITLIST");
        tqwl.setWaitlistNumber(1);
        com.railwayBooking.Entity.TatkalPassengerAllocation pax = new com.railwayBooking.Entity.TatkalPassengerAllocation();
        pax.setPassengerName("Rohan");
        pax.setAge(29);
        pax.setGender("M");
        pax.setBerthPreference("LOWER");
        tqwl.setPassengers(new java.util.ArrayList<>(List.of(pax)));

        when(tatkalRepository.findById(707L)).thenReturn(Optional.of(saved));
        when(tatkalRepository.findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                "12951", journeyDate, "3A", "TATKAL_WAITLIST", List.of("CANCELLED"))).thenReturn(List.of(tqwl), List.of());

        tatkalService.cancelTatkal(707L);
        verify(publisher, times(1)).publishTatkalCancelled(saved);
        verify(publisher, times(1)).publishTatkalUpgraded(tqwl);
    }
}
