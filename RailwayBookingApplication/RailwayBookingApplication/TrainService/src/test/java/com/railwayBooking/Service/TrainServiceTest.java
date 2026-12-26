package com.railwayBooking.Service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Arrays;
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
import com.railwayBooking.DTO.StationSuggestionDTO;
import com.railwayBooking.DTO.TrainStatusDTO;
import com.railwayBooking.Entity.Train;
import com.railwayBooking.Exception.InsufficientSeatsException;
import com.railwayBooking.Exception.TrainNotFoundException;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Messaging.TrainDemandTracker;
import com.railwayBooking.Repository.TrainRepository;

@ExtendWith(MockitoExtension.class)
class TrainServiceTest {

    @Mock
    private TrainRepository trainRepository;

    @InjectMocks
    private TrainService trainService;

    private Train sampleTrain;

    @BeforeEach
    void setUp() {
        sampleTrain = new Train();
        sampleTrain.setTrainId(1L);
        sampleTrain.setTrainNumber("12345");
        sampleTrain.setTrainName("Rajdhani Express");
        sampleTrain.setSource("Delhi");
        sampleTrain.setDestination("Mumbai");
        sampleTrain.setTotalSeats(100);
        sampleTrain.setAvailableSeats(50);
        sampleTrain.setTatkalQuota(20);
        sampleTrain.setTatkalAvailable(10);
        sampleTrain.setDepartureTime("06:30");
        sampleTrain.setArrivalTime("20:15");
        sampleTrain.setDurationMinutes(825);
        sampleTrain.setDistanceKm(1386);
        sampleTrain.setTrainType("RAJDHANI");
        sampleTrain.setAvailableClasses("SL,3A,2A,1A");
        sampleTrain.setIntermediateStations("Kota,Vadodara,Surat");
        sampleTrain.setFare(1500.0);
    }

    @Test
    @DisplayName("Should successfully save and return a train")
    void testAddTrain() {
        when(trainRepository.save(any(Train.class))).thenReturn(sampleTrain);

        Train savedTrain = trainService.addTrain(sampleTrain);

        assertNotNull(savedTrain);
        assertEquals("12345", savedTrain.getTrainNumber());
        assertEquals("Rajdhani Express", savedTrain.getTrainName());
        verify(trainRepository, times(1)).save(sampleTrain);
    }

    @Test
    @DisplayName("Should return all trains")
    void testGetAllTrains() {
        Train secondTrain = new Train();
        secondTrain.setTrainId(2L);
        secondTrain.setTrainNumber("67890");
        secondTrain.setTrainName("Shatabdi Express");

        when(trainRepository.findAll()).thenReturn(Arrays.asList(sampleTrain, secondTrain));

        List<Train> trains = trainService.getAllTrains();

        assertNotNull(trains);
        assertEquals(2, trains.size());
        verify(trainRepository, times(1)).findAll();
    }

    @Test
    @DisplayName("Should return train by train number when found")
    void testGetTrainByNumber_Success() {
        when(trainRepository.findByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));

        Train result = trainService.getTrainByNumber("12345");

        assertNotNull(result);
        assertEquals("12345", result.getTrainNumber());
        assertEquals("Delhi", result.getSource());
        verify(trainRepository, times(1)).findByTrainNumber("12345");
    }

    @Test
    @DisplayName("Should throw TrainNotFoundException when train number does not exist")
    void testGetTrainByNumber_NotFound() {
        when(trainRepository.findByTrainNumber("99999")).thenReturn(Optional.empty());

        assertThrows(TrainNotFoundException.class, () -> trainService.getTrainByNumber("99999"));
        verify(trainRepository, times(1)).findByTrainNumber("99999");
    }

    @Test
    @DisplayName("Should search trains by source and destination case-insensitively")
    void testSearchTrain() {
        when(trainRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase("Delhi", "Mumbai"))
                .thenReturn(List.of(sampleTrain));

        List<Train> results = trainService.searchTrain("Delhi", "Mumbai");

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals("Delhi", results.get(0).getSource());
        assertEquals("Mumbai", results.get(0).getDestination());
    }

    @Test
    @DisplayName("Should decrease seats successfully when enough seats are available")
    void testDecreaseSeat_Success() {
        when(trainRepository.findWithLockByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));
        when(trainRepository.save(any(Train.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Train updated = trainService.decreaseSeat("12345", 5);

        assertNotNull(updated);
        assertEquals(45, updated.getAvailableSeats());
        verify(trainRepository, times(1)).save(sampleTrain);
    }

    @Test
    @DisplayName("Should throw InsufficientSeatsException when requested seats exceed available seats")
    void testDecreaseSeat_InsufficientSeats() {
        when(trainRepository.findWithLockByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));

        assertThrows(InsufficientSeatsException.class, () -> trainService.decreaseSeat("12345", 60));
        verify(trainRepository, never()).save(any(Train.class));
    }

    @Test
    @DisplayName("Should increase seats successfully without exceeding total seats")
    void testIncreaseSeat_Success() {
        when(trainRepository.findWithLockByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));
        when(trainRepository.save(any(Train.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Train updated = trainService.increaseSeat("12345", 10);

        assertNotNull(updated);
        assertEquals(60, updated.getAvailableSeats());
        verify(trainRepository, times(1)).save(sampleTrain);
    }

    @Test
    @DisplayName("Should delete train successfully when found")
    void testDeleteTrain_Success() {
        when(trainRepository.findByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));
        doNothing().when(trainRepository).delete(sampleTrain);

        trainService.deleteTrain("12345");

        verify(trainRepository, times(1)).delete(sampleTrain);
    }

    @Test
    @DisplayName("Should decrease and increase Tatkal quota seats safely")
    void testTatkalQuotaAdjustment() {
        when(trainRepository.findWithLockByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));
        when(trainRepository.save(any(Train.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Train decreased = trainService.decreaseTatkalSeat("12345", 4);
        assertEquals(6, decreased.getTatkalAvailable());

        assertThrows(InsufficientSeatsException.class, () -> trainService.decreaseTatkalSeat("12345", 8));

        Train increased = trainService.increaseTatkalSeat("12345", 100);
        assertEquals(20, increased.getTatkalAvailable()); // capped at tatkalQuota=20
    }

    @Test
    @DisplayName("Should generate simulated live running status with stops")
    void testGetLiveStatus() {
        when(trainRepository.findByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));

        TrainStatusDTO status = trainService.getLiveStatus("12345");

        assertNotNull(status);
        assertEquals("12345", status.getTrainNumber());
        assertEquals("SIMULATED", status.getDataSource());
        assertEquals(5, status.getStops().size()); // Delhi + 3 intermediate + Mumbai
        assertEquals("Delhi", status.getStops().get(0).getStationName());
        assertEquals("Mumbai", status.getStops().get(4).getStationName());
        assertTrue(status.getPercentageComplete() >= 0 && status.getPercentageComplete() <= 100);
    }

    @Test
    @DisplayName("Should serve Loko live status even when train is not in local DB and fall back cleanly when unavailable")
    void testGetLiveStatusWithLokoClientAndFallback() throws Exception {
        LokoLiveStatusClient mockLoko = mock(LokoLiveStatusClient.class);
        var field = TrainService.class.getDeclaredField("lokoLiveStatusClient");
        field.setAccessible(true);
        field.set(trainService, mockLoko);

        when(mockLoko.isEnabled()).thenReturn(true);

        TrainStatusDTO liveDto = new TrainStatusDTO();
        liveDto.setTrainNumber("22691");
        liveDto.setTrainName("Rajdhani Express");
        liveDto.setStatus("ON_TIME");
        liveDto.setDataSource("LOKO_IXIGO");

        when(trainRepository.findByTrainNumber("22691")).thenReturn(Optional.empty());
        when(mockLoko.fetchLiveStatus("22691", null, null)).thenReturn(Optional.of(liveDto));

        TrainStatusDTO externalResult = trainService.getLiveStatus("22691");
        assertEquals("LOKO_IXIGO", externalResult.getDataSource());
        assertEquals("Rajdhani Express", externalResult.getTrainName());

        when(trainRepository.findByTrainNumber("12345")).thenReturn(Optional.of(sampleTrain));
        when(mockLoko.fetchLiveStatus("12345", null, sampleTrain)).thenReturn(Optional.empty());

        TrainStatusDTO fallbackResult = trainService.getLiveStatus("12345");
        assertEquals("SIMULATED_FALLBACK", fallbackResult.getDataSource());

        when(trainRepository.findByTrainNumber("99999")).thenReturn(Optional.empty());
        when(mockLoko.fetchLiveStatus("99999", null, null)).thenReturn(Optional.empty());
        assertThrows(TrainNotFoundException.class, () -> trainService.getLiveStatus("99999"));
    }

    @Test
    @DisplayName("Should find Singrauli->JBP and Dhanbad->JBP trains when searching Katni->Jabalpur with dynamic segment pricing")
    void testIntermediateStopSearchAndDynamicSegmentPricing() {
        Train singrauliJbp = new Train();
        singrauliJbp.setTrainNumber("11652");
        singrauliJbp.setTrainName("Singrauli Jabalpur Intercity");
        singrauliJbp.setSource("Singrauli (SGRL)");
        singrauliJbp.setDestination("Jabalpur (JBP)");
        singrauliJbp.setIntermediateStations("Bargawan,Beohari,Katni,Sihora Road");
        singrauliJbp.setTotalSeats(400);
        singrauliJbp.setAvailableSeats(320); // 20% occupied -> standard 1.0x
        singrauliJbp.setFare(260.0);
        singrauliJbp.setDistanceKm(360);
        singrauliJbp.setDurationMinutes(400);

        Train dhanbadJbp = new Train();
        dhanbadJbp.setTrainNumber("11448");
        dhanbadJbp.setTrainName("Shaktipunj Express");
        dhanbadJbp.setSource("Dhanbad (DHN)");
        dhanbadJbp.setDestination("Jabalpur (JBP)");
        dhanbadJbp.setIntermediateStations("Gomoh,Barkakana,Chopan,Singrauli,Beohari,Katni,Sihora Road");
        dhanbadJbp.setTotalSeats(600);
        dhanbadJbp.setAvailableSeats(90); // 85% occupied -> peak surge 1.4x
        dhanbadJbp.setFare(480.0);
        dhanbadJbp.setDistanceKm(875);
        dhanbadJbp.setDurationMinutes(1200);

        when(trainRepository.findAll()).thenReturn(List.of(singrauliJbp, dhanbadJbp));

        // Search via full name OR station codes (KTE -> JBP)
        List<Train> byNames = trainService.searchTrain("katni", "jabalpur");
        assertEquals(2, byNames.size());
        assertEquals("Katni", byNames.get(0).getMatchedSource());
        assertEquals("Jabalpur (JBP)", byNames.get(0).getMatchedDestination());
        assertTrue(byNames.get(0).getDynamicFare() < singrauliJbp.getFare());
        assertTrue(byNames.get(1).getDynamicMultiplier() >= 1.4);

        List<Train> byCodes = trainService.searchTrain("KTE", "jbp");
        assertEquals(2, byCodes.size());

        // Reverse direction must NOT match
        List<Train> reverse = trainService.searchTrain("Jabalpur", "Katni");
        assertTrue(reverse.isEmpty());

        // Station suggestions include intermediate stops with codes and train counts
        List<StationSuggestionDTO> suggestions = trainService.getStationSuggestions("kat", "");
        assertFalse(suggestions.isEmpty());
        assertEquals("Katni", suggestions.get(0).getStationName());
        assertEquals("KTE", suggestions.get(0).getStationCode());
        assertEquals(2, suggestions.get(0).getTrainCount());
    }

    @Test
    @DisplayName("DynamicPricingService should incorporate RabbitMQ booking velocity and date urgency")
    void testDynamicPricingWithRabbitMqVelocity() {
        TrainDemandTracker tracker = new TrainDemandTracker();
        for (int i = 0; i < 6; i++) {
            RailwayEvent ev = new RailwayEvent();
            ev.setEventType("BOOKING_CREATED");
            ev.setTrainNumber("11652");
            ev.setSeatsBooked(1);
            tracker.recordEvent(ev);
        }

        StationCatalogService catalog = new StationCatalogService();
        DynamicPricingService pricing = new DynamicPricingService(catalog, tracker);

        Train t = new Train();
        t.setTrainNumber("11652");
        t.setTrainName("Singrauli Jabalpur Intercity");
        t.setSource("Singrauli (SGRL)");
        t.setDestination("Jabalpur (JBP)");
        t.setIntermediateStations("Bargawan,Beohari,Katni,Sihora Road");
        t.setTotalSeats(100);
        t.setAvailableSeats(40); // 60% occupied (+0.20)
        t.setFare(300.0);
        t.setDistanceKm(350);
        t.setDurationMinutes(400);

        DynamicFareQuoteDTO quote = pricing.buildQuote(
                t, "Katni", "Jabalpur", "3A", java.time.LocalDate.now().plusDays(1), false);
        // 60% occupied (+0.20) + tomorrow (+0.10) + 6 bookings velocity (+0.10) = 1.40x
        assertEquals(1.40, quote.getDynamicMultiplier(), 0.01);
        assertEquals("Katni", quote.getBoardingStation());
        assertEquals("Jabalpur (JBP)", quote.getDestinationStation());
        assertTrue(quote.getSegmentBaseFare() < 300.0);
        assertTrue(quote.getClassUnitFare() > quote.getDynamicSlUnitFare());

        // Duplicate eventId redelivery must be deduplicated cleanly
        RailwayEvent dup = new RailwayEvent();
        dup.setEventId("dup-ev-1");
        dup.setEventType("BOOKING_CREATED");
        dup.setTrainNumber("11652");
        dup.setSeatsBooked(2);
        tracker.recordEvent(dup);
        tracker.recordEvent(dup);
        assertEquals(8, tracker.getRecentBookingVelocity("11652"));
        assertEquals(8, tracker.getAllTrainVelocities().get("11652"));

        org.springframework.test.util.ReflectionTestUtils.setField(trainService, "demandTracker", tracker);
        assertEquals(1, ((java.util.Map<?, ?>) trainService.getMessagingStatus().get("activeTrainVelocities")).size());
    }
}
