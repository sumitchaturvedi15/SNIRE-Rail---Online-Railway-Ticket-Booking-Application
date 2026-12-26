package com.railwayBooking.Service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.railwayBooking.DTO.AllocationResult;
import com.railwayBooking.DTO.CoachMapDTO;
import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.TrainDTO;
import com.railwayBooking.Entity.PassengerAllocation;
import com.railwayBooking.Entity.Reservation;
import com.railwayBooking.Feign.PaymentFeignClient;
import com.railwayBooking.Feign.TrainFeignClient;
import com.railwayBooking.Messaging.BookingEventPublisher;
import com.railwayBooking.Messaging.PaymentSucceededConsumer;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Repository.ReservationRepository;

@ExtendWith(MockitoExtension.class)
class BerthAndReservationServiceTest {

    @Mock
    private TrainFeignClient trainFeignClient;

    @Mock
    private ReservationRepository reservationRepository;

    @Mock
    private PaymentFeignClient paymentFeignClient;

    @Spy
    private BerthAllocationService berthAllocationService = new BerthAllocationService();

    @InjectMocks
    private WaitlistService waitlistService;

    @InjectMocks
    private ReservationService reservationService;

    private TrainDTO sampleTrain;

    @BeforeEach
    void setUp() {
        sampleTrain = new TrainDTO();
        sampleTrain.setTrainNumber("12951");
        sampleTrain.setTrainName("Mumbai Rajdhani");
        sampleTrain.setSource("New Delhi");
        sampleTrain.setDestination("Mumbai Central");
        sampleTrain.setAvailableSeats(40);
        sampleTrain.setTotalSeats(200);
        sampleTrain.setFare(1000.0);

        // Inject real WaitlistService wired with mocks into ReservationService
        org.springframework.test.util.ReflectionTestUtils.setField(waitlistService, "repo", reservationRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(waitlistService, "berthAlloc", berthAllocationService);
        org.springframework.test.util.ReflectionTestUtils.setField(reservationService, "waitlistService", waitlistService);
    }

    @Test
    @DisplayName("BerthAllocationService should support SL/3A/2A/1A/CC layouts and prioritize seniors for LOWER")
    void testBerthAllocationAllClassesAndSeniorPriority() {
        assertEquals("S", berthAllocationService.getCoachPrefix("SL"));
        assertEquals(72, berthAllocationService.getBerthsPerCoach("SL"));
        assertEquals("B", berthAllocationService.getCoachPrefix("3A"));
        assertEquals(64, berthAllocationService.getBerthsPerCoach("3A"));
        assertEquals("A", berthAllocationService.getCoachPrefix("2A"));
        assertEquals(48, berthAllocationService.getBerthsPerCoach("2A"));
        assertEquals("H", berthAllocationService.getCoachPrefix("1A"));
        assertEquals(24, berthAllocationService.getBerthsPerCoach("1A"));
        assertEquals("C", berthAllocationService.getCoachPrefix("CC"));
        assertEquals(78, berthAllocationService.getBerthsPerCoach("CC"));

        Set<String> occupied = new LinkedHashSet<>();
        List<BerthAllocationService.PassengerSpec> family = List.of(
                new BerthAllocationService.PassengerSpec("Young Adult", 24, "M", "UPPER"),
                new BerthAllocationService.PassengerSpec("Senior Citizen", 68, "F", "NO_PREF") // senior gets LOWER priority
        );

        List<AllocationResult> allocated = berthAllocationService.allocateGroup("3A", family, occupied);
        assertEquals(2, allocated.size());
        assertEquals("LOWER", allocated.get(1).getBerthType()); // Senior assigned LOWER berth first
        assertEquals(allocated.get(0).getCoachNumber(), allocated.get(1).getCoachNumber());

        CoachMapDTO map = berthAllocationService.buildCoachMap("12951", LocalDate.now().plusDays(1), "CC", List.of());
        assertEquals(78 * 2, map.getTotalCapacity());
        assertEquals("WINDOW", map.getBerths().get(0).getBerthType());
    }

    @Test
    @DisplayName("ReservationService should allocate family berths and calculate 3A fare with 5% GST")
    void testGroupBookingConfirmed() {
        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(sampleTrain);
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                anyString(), any(), anyString(), anyList())).thenReturn(List.of());
        when(trainFeignClient.decreaseSeat("12951", 2)).thenReturn(sampleTrain);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            r.setReservationId(101L);
            return r;
        });
        when(paymentFeignClient.createOrder(any(PaymentRequest.class))).thenReturn("{\"id\":\"order_1\"}");

        Reservation req = new Reservation();
        req.setTrainNumber("12951");
        req.setCoachClass("3A");
        req.setJourneyDate(LocalDate.now().plusDays(2));

        PassengerAllocation p1 = new PassengerAllocation();
        p1.setPassengerName("Aarav");
        p1.setAge(28);
        p1.setGender("M");
        p1.setBerthPreference("UPPER");

        PassengerAllocation p2 = new PassengerAllocation();
        p2.setPassengerName("Meera");
        p2.setAge(65);
        p2.setGender("F");
        p2.setBerthPreference("LOWER");

        req.setPassengers(new ArrayList<>(List.of(p1, p2)));

        Reservation saved = reservationService.bookTicket(req);
        assertEquals("PENDING_PAYMENT", saved.getStatus());
        assertEquals("GENERAL", saved.getBookingType());
        assertEquals(2, saved.getSeatsBooked());
        assertEquals(100, saved.getConfirmationProbability());
        // Base fare = 1000 * 2.1 * 2 = 4200, GST 5% = 210, Convenience = 30 => Total = 4440
        assertEquals(4200.0, saved.getBaseFare());
        assertEquals(210.0, saved.getGstAmount());
        assertEquals(30.0, saved.getConvenienceFee());
        assertEquals(4440.0, saved.getTotalFare());
        assertNotNull(saved.getAllocatedBerthsSummary());
        assertEquals("LOWER", saved.getPassengers().get(1).getBerthType());
    }

    @Test
    @DisplayName("ReservationService should place booking in RAC when seats are 0 and upgrade on cancellation")
    void testRacBookingAndAutoUpgrade() {
        sampleTrain.setAvailableSeats(0);
        LocalDate date = LocalDate.now().plusDays(1);

        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(sampleTrain);
        when(reservationRepository.countByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotIn(
                "12951", date, "SL", "RAC", List.of("CANCELLED"))).thenReturn(0L);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            if (r.getReservationId() == null) r.setReservationId(202L);
            return r;
        });

        Reservation req = new Reservation();
        req.setTrainNumber("12951");
        req.setPassengerName("Kiran");
        req.setSeatsBooked(1);
        req.setCoachClass("SL");
        req.setJourneyDate(date);

        Reservation racSaved = reservationService.bookTicket(req);
        assertEquals("RAC", racSaved.getBookingType());
        assertEquals(1, racSaved.getWaitlistNumber());
        assertTrue(racSaved.getConfirmationProbability() >= 65);

        // Simulate confirming RAC payment -> status becomes RAC
        when(reservationRepository.findById(202L)).thenReturn(Optional.of(racSaved));
        reservationService.confirmReservation(202L);
        assertEquals("RAC", racSaved.getStatus());

        // Now cancel an existing confirmed booking -> should upgrade RAC 202 to CONFIRMED
        Reservation confirmedBooking = new Reservation();
        confirmedBooking.setReservationId(100L);
        confirmedBooking.setTrainNumber("12951");
        confirmedBooking.setJourneyDate(date);
        confirmedBooking.setCoachClass("SL");
        confirmedBooking.setSeatsBooked(1);
        confirmedBooking.setBookingType("GENERAL");
        confirmedBooking.setStatus("CONFIRMED");

        when(reservationRepository.findById(100L)).thenReturn(Optional.of(confirmedBooking));
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                "12951", date, "SL", "RAC", List.of("CANCELLED"))).thenReturn(List.of(racSaved), List.of());
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                "12951", date, "SL", "WAITLIST", List.of("CANCELLED"))).thenReturn(List.of());
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                "12951", date, "SL", List.of("CANCELLED"))).thenReturn(List.of());

        String cancelMsg = reservationService.cancelReservation(100L);
        assertEquals("Reservation Cancelled Successfully", cancelMsg);
        assertEquals("CONFIRMED", racSaved.getStatus());
        assertEquals("GENERAL", racSaved.getBookingType());
        assertNull(racSaved.getWaitlistNumber());
        assertNotNull(racSaved.getBerthNumber());
        verify(trainFeignClient, never()).increaseSeat(anyString(), anyInt());
    }

    @Test
    @DisplayName("ReservationService should allocate 6-passenger group cleanly and reject invalid passenger names")
    void testGroupOfSixAndNameValidation() {
        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(sampleTrain);

        Reservation invalidNameReq = new Reservation();
        invalidNameReq.setTrainNumber("12951");
        invalidNameReq.setCoachClass("SL");
        invalidNameReq.setJourneyDate(LocalDate.now().plusDays(2));
        PassengerAllocation badPax = new PassengerAllocation();
        badPax.setPassengerName("User123");
        badPax.setAge(25);
        badPax.setGender("M");
        invalidNameReq.setPassengers(new ArrayList<>(List.of(badPax)));

        assertThrows(IllegalArgumentException.class, () -> reservationService.bookTicket(invalidNameReq));

        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                anyString(), any(), anyString(), anyList())).thenReturn(List.of());
        when(trainFeignClient.decreaseSeat("12951", 6)).thenReturn(sampleTrain);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            r.setReservationId(303L);
            return r;
        });

        Reservation groupReq = new Reservation();
        groupReq.setTrainNumber("12951");
        groupReq.setCoachClass("SL");
        groupReq.setJourneyDate(LocalDate.now().plusDays(2));

        List<PassengerAllocation> sixPax = new ArrayList<>();
        String[] names = { "Aarav Kumar", "Priya Kumar", "Rohan Kumar", "Meera Devi", "Suresh Kumar", "Kavya Kumar" };
        for (int i = 0; i < names.length; i++) {
            PassengerAllocation p = new PassengerAllocation();
            p.setPassengerName(names[i]);
            p.setAge(i == 3 ? 65 : 22 + i * 5);
            p.setGender(i % 2 == 0 ? "M" : "F");
            p.setBerthPreference("LOWER");
            sixPax.add(p);
        }
        groupReq.setPassengers(sixPax);

        Reservation saved = reservationService.bookTicket(groupReq);
        assertEquals(6, saved.getSeatsBooked());
        assertEquals(6, saved.getPassengers().size());
        assertEquals("CONFIRMED", saved.getPassengers().get(5).getPassengerStatus());
    }

    @Test
    @DisplayName("Should apply DynamicFareQuote, publish RabbitMQ events, handle partial RAC restore, and idempotently confirm via RabbitMQ")
    void testDynamicQuoteRabbitMqAndPartialRacRestore() {
        BookingEventPublisher publisher = mock(BookingEventPublisher.class);
        org.springframework.test.util.ReflectionTestUtils.setField(reservationService, "bookingEventPublisher", publisher);

        DynamicFareQuoteDTO quote = new DynamicFareQuoteDTO();
        quote.setBoardingStation("Katni");
        quote.setDestinationStation("Jabalpur (JBP)");
        quote.setClassUnitFare(315.0);
        quote.setDynamicMultiplier(1.25);
        quote.setPricingTier("HIGH_DEMAND");
        quote.setPricingReason("65% occupancy • +25% dynamic flexi-fare • Segment: Katni -> Jabalpur");

        when(trainFeignClient.getTrainByNumber("12951")).thenReturn(sampleTrain);
        when(trainFeignClient.getFareQuote(eq("12951"), anyString(), anyString(), eq("3A"), any(), eq(false)))
                .thenReturn(quote);
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                anyString(), any(), anyString(), anyList())).thenReturn(List.of());
        when(trainFeignClient.decreaseSeat("12951", 1)).thenReturn(sampleTrain);
        when(reservationRepository.save(any(Reservation.class))).thenAnswer(inv -> {
            Reservation r = inv.getArgument(0);
            if (r.getReservationId() == null) r.setReservationId(404L);
            return r;
        });

        Reservation req = new Reservation();
        req.setTrainNumber("12951");
        req.setPassengerName("Sneha Tiwari");
        req.setSeatsBooked(1);
        req.setCoachClass("3A");
        req.setBoardingStation("Katni");
        req.setDestinationStation("Jabalpur");
        req.setJourneyDate(LocalDate.now().plusDays(1));

        Reservation saved = reservationService.bookTicket(req);
        assertEquals(1.25, saved.getDynamicMultiplier());
        assertEquals("HIGH_DEMAND", saved.getPricingTier());
        assertEquals(315.0, saved.getBaseFare());
        assertEquals(16.0, saved.getGstAmount());
        assertEquals(30.0, saved.getConvenienceFee());
        assertEquals(361.0, saved.getTotalFare());
        verify(publisher, times(1)).publishBookingCreated(saved);

        // Idempotent RabbitMQ confirmation
        when(reservationRepository.findById(404L)).thenReturn(Optional.of(saved));
        PaymentSucceededConsumer consumer = new PaymentSucceededConsumer();
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "reservationService", reservationService);
        RailwayEvent payEv = new RailwayEvent();
        payEv.setReservationId(404L);
        consumer.onPaymentSucceeded(payEv);
        assertEquals("CONFIRMED", saved.getStatus());
        verify(publisher, times(1)).publishBookingConfirmed(saved);

        // Second duplicate RabbitMQ delivery or Feign confirm must be idempotent without duplicate events
        assertEquals("Already Confirmed (CONFIRMED)", reservationService.confirmReservationIdempotent(404L));
        assertEquals("Already Confirmed (CONFIRMED)", reservationService.confirmReservation(404L));
        verify(publisher, times(1)).publishBookingConfirmed(saved);

        // Partial RAC restore bug fix check: 2 seats freed, 1 RAC seat absorbed -> only 1 restored
        org.springframework.test.util.ReflectionTestUtils.setField(waitlistService, "bookingEventPublisher", publisher);
        LocalDate date = saved.getJourneyDate();
        Reservation twoSeatBooking = new Reservation();
        twoSeatBooking.setReservationId(505L);
        twoSeatBooking.setTrainNumber("12951");
        twoSeatBooking.setJourneyDate(date);
        twoSeatBooking.setCoachClass("3A");
        twoSeatBooking.setSeatsBooked(2);
        twoSeatBooking.setBookingType("GENERAL");
        twoSeatBooking.setStatus("CONFIRMED");

        Reservation oneSeatRac = new Reservation();
        oneSeatRac.setReservationId(606L);
        oneSeatRac.setTrainNumber("12951");
        oneSeatRac.setJourneyDate(date);
        oneSeatRac.setCoachClass("3A");
        oneSeatRac.setSeatsBooked(1);
        oneSeatRac.setPassengerName("Riya");
        oneSeatRac.setBookingType("RAC");
        oneSeatRac.setStatus("RAC");

        when(reservationRepository.findById(505L)).thenReturn(Optional.of(twoSeatBooking));
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                "12951", date, "3A", "RAC", List.of("CANCELLED"))).thenReturn(List.of(oneSeatRac), List.of());
        when(reservationRepository.findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                "12951", date, "3A", "WAITLIST", List.of("CANCELLED"))).thenReturn(List.of());

        reservationService.cancelReservation(505L);
        verify(trainFeignClient, times(1)).increaseSeat("12951", 1);
        verify(publisher, times(1)).publishBookingCancelled(twoSeatBooking);
        verify(publisher, times(1)).publishBookingUpgraded(oneSeatRac);
    }
}
