package com.railwayBooking.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.PopularRouteDTO;
import com.railwayBooking.DTO.StationStopDTO;
import com.railwayBooking.DTO.StationSuggestionDTO;
import com.railwayBooking.DTO.TrainStatusDTO;
import com.railwayBooking.Entity.Train;
import com.railwayBooking.Exception.InsufficientSeatsException;
import com.railwayBooking.Exception.TrainNotFoundException;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Messaging.TrainDemandEventConsumer;
import com.railwayBooking.Messaging.TrainDemandTracker;
import com.railwayBooking.Repository.TrainRepository;

@Service
public class TrainService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private TrainRepository trainRepository;

    @Autowired(required = false)
    private StationCatalogService stationCatalogService;

    @Autowired(required = false)
    private DynamicPricingService dynamicPricingService;

    @Autowired(required = false)
    private TrainDemandEventConsumer demandEventConsumer;

    @Autowired(required = false)
    private TrainDemandTracker demandTracker;

    @Autowired(required = false)
    private LokoLiveStatusClient lokoLiveStatusClient;

    private StationCatalogService catalog() {
        if (stationCatalogService == null) {
            stationCatalogService = new StationCatalogService();
        }
        return stationCatalogService;
    }

    private DynamicPricingService pricing() {
        if (dynamicPricingService == null) {
            dynamicPricingService = new DynamicPricingService(catalog(), demandTracker);
        }
        return dynamicPricingService;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void ensureInitialFleetIfEmpty() {
        if (trainRepository.count() == 0) {
            seedDemoFleet();
        }
    }

    public Train addTrain(Train train) {
        normalizeTrainFields(train);

        if (train.getSource() != null && train.getDestination() != null
                && train.getSource().equalsIgnoreCase(train.getDestination())) {
            throw new IllegalArgumentException("Source and destination stations cannot be the same");
        }
        if (train.getTrainNumber() != null
                && trainRepository.findByTrainNumber(train.getTrainNumber()).isPresent()) {
            throw new IllegalArgumentException("Train already exists with number: " + train.getTrainNumber());
        }
        if (train.getTotalSeats() != null
                && train.getAvailableSeats() != null
                && train.getAvailableSeats() > train.getTotalSeats()) {
            throw new IllegalArgumentException("Available seats cannot exceed total seats");
        }
        if (train.getTatkalQuota() != null
                && train.getTatkalAvailable() != null
                && train.getTatkalAvailable() > train.getTatkalQuota()) {
            throw new IllegalArgumentException("Available Tatkal seats cannot exceed Tatkal quota");
        }
        applyScheduleAndQuotaDefaults(train, true);
        Train saved = trainRepository.save(train);
        pricing().enrichTrainPricing(saved, saved.getSource(), saved.getDestination(), null);
        if (demandEventConsumer != null) {
            demandEventConsumer.publishTrainInventoryUpdated(saved, "TRAIN_ADDED");
        }
        return saved;
    }

    public List<Train> getAllTrains() {
        List<Train> list = trainRepository.findAll();
        for (Train t : list) {
            pricing().enrichTrainPricing(t, t.getSource(), t.getDestination(), null);
        }
        return list;
    }

    public Train getTrainByNumber(String trainNumber) {
        String number = trainNumber != null ? trainNumber.trim() : "";
        Train train = trainRepository.findByTrainNumber(number)
                .orElseThrow(() -> new TrainNotFoundException("Train not found with number: " + trainNumber));
        pricing().enrichTrainPricing(train, train.getSource(), train.getDestination(), null);
        return train;
    }

    public List<Train> searchTrain(String source, String destination) {
        return searchTrain(source, destination, null);
    }

    public List<Train> searchTrain(String source, String destination, LocalDate journeyDate) {
        String cleanSource = source != null ? source.trim() : "";
        String cleanDestination = destination != null ? destination.trim() : "";

        if (cleanSource.isEmpty() && cleanDestination.isEmpty()) {
            return getAllTrains();
        }
        if (!cleanSource.isEmpty() && !cleanDestination.isEmpty()
                && cleanSource.equalsIgnoreCase(cleanDestination)) {
            throw new IllegalArgumentException("Origin and destination stations cannot be the same");
        }

        List<Train> allTrains = trainRepository.findAll();
        if (allTrains != null && !allTrains.isEmpty()) {
            List<Train> matched = new ArrayList<>();
            for (Train train : allTrains) {
                if (catalog().matchRoute(train, cleanSource, cleanDestination) != null) {
                    pricing().enrichTrainPricing(train, cleanSource, cleanDestination, journeyDate);
                    matched.add(train);
                }
            }
            return matched;
        }

        // Fallback for isolated repository query mocks
        List<Train> direct = trainRepository.findBySourceIgnoreCaseAndDestinationIgnoreCase(cleanSource, cleanDestination);
        if (direct == null || direct.isEmpty()) {
            direct = trainRepository.findBySourceAndDestination(cleanSource, cleanDestination);
        }
        if (direct != null) {
            for (Train t : direct) {
                pricing().enrichTrainPricing(t, cleanSource, cleanDestination, journeyDate);
            }
        }
        return direct != null ? direct : List.of();
    }

    public List<StationSuggestionDTO> getStationSuggestions(String query, String fromStation) {
        return catalog().buildStationSuggestions(trainRepository.findAll(), query, fromStation);
    }

    public List<PopularRouteDTO> getPopularRoutes() {
        List<Train> trains = getAllTrains();
        Map<String, PopularRouteDTO> routes = new LinkedHashMap<>();

        // Highlight multi-train and intermediate-stop corridors first
        List<String[]> highlightPairs = List.of(
                new String[] { "Katni", "Jabalpur" },
                new String[] { "Singrauli", "Jabalpur" },
                new String[] { "Dhanbad", "Jabalpur" },
                new String[] { "Mumbai", "Surat" },
                new String[] { "Mumbai", "New Delhi" },
                new String[] { "Mumbai", "Pune" }
        );

        for (String[] pair : highlightPairs) {
            List<Train> matching = searchTrain(pair[0], pair[1]);
            if (!matching.isEmpty()) {
                double minFare = matching.stream()
                        .mapToDouble(t -> t.getDynamicFare() != null ? t.getDynamicFare() : t.getFare())
                        .min()
                        .orElse(0);
                PopularRouteDTO dto = new PopularRouteDTO();
                dto.setSource(pair[0]);
                dto.setDestination(pair[1]);
                dto.setTrainCount(matching.size());
                dto.setStartingFare(minFare);
                Train first = matching.get(0);
                dto.setSampleTrain("#" + first.getTrainNumber() + " " + first.getTrainName());
                dto.setViaNote(matching.size() > 1 ? matching.size() + " trains available" : first.getSource() + " \u2192 " + first.getDestination());
                routes.put(pair[0] + "->" + pair[1], dto);
            }
        }

        for (Train t : trains) {
            if (routes.size() >= 8) break;
            String srcName = catalog().canonicalDisplayName(t.getSource());
            String dstName = catalog().canonicalDisplayName(t.getDestination());
            String key = srcName + "->" + dstName;
            if (!routes.containsKey(key)) {
                PopularRouteDTO dto = new PopularRouteDTO();
                dto.setSource(srcName);
                dto.setDestination(dstName);
                dto.setTrainCount(1);
                dto.setStartingFare(t.getDynamicFare() != null ? t.getDynamicFare() : t.getFare());
                dto.setSampleTrain("#" + t.getTrainNumber() + " " + t.getTrainName());
                dto.setViaNote("Direct corridor");
                routes.put(key, dto);
            }
        }

        return new ArrayList<>(routes.values());
    }

    public DynamicFareQuoteDTO getFareQuote(
            String trainNumber,
            String source,
            String destination,
            String coachClass,
            LocalDate journeyDate,
            boolean isTatkal) {
        Train train = getTrainByNumber(trainNumber);
        return pricing().buildQuote(train, source, destination, coachClass, journeyDate, isTatkal);
    }

    public List<RailwayEvent> getRecentMessagingEvents() {
        return demandTracker != null ? demandTracker.getRecentEvents() : List.of();
    }

    public Map<String, Object> getMessagingStatus() {
        List<RailwayEvent> events = getRecentMessagingEvents();
        Map<String, Integer> velocities = demandTracker != null
                ? demandTracker.getAllTrainVelocities()
                : Map.of();
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("brokerEnabled", demandEventConsumer != null);
        status.put("exchange", com.railwayBooking.Messaging.RabbitMQConfig.EXCHANGE_NAME);
        status.put("deadLetterExchange", com.railwayBooking.Messaging.RabbitMQConfig.DLX_NAME);
        status.put("deadLetterQueue", com.railwayBooking.Messaging.RabbitMQConfig.DLQ_NAME);
        status.put("trainQueue", com.railwayBooking.Messaging.RabbitMQConfig.TRAIN_DEMAND_EVENTS_QUEUE);
        status.put("activeTrainVelocities", velocities);
        status.put("recentEventCount", events.size());
        status.put("recentEvents", events);
        return status;
    }

    public Train updateTrain(String trainNumber, Train updatedTrain) {
        String number = trainNumber != null ? trainNumber.trim() : "";
        Train train = trainRepository.findByTrainNumber(number)
                .orElseThrow(() -> new TrainNotFoundException("Train not found with number: " + trainNumber));

        if (updatedTrain.getSource() != null && updatedTrain.getDestination() != null
                && updatedTrain.getSource().trim().equalsIgnoreCase(updatedTrain.getDestination().trim())) {
            throw new IllegalArgumentException("Source and destination stations cannot be the same");
        }
        if (updatedTrain.getTotalSeats() != null
                && updatedTrain.getAvailableSeats() != null
                && updatedTrain.getAvailableSeats() > updatedTrain.getTotalSeats()) {
            throw new IllegalArgumentException("Available seats cannot exceed total seats");
        }

        String oldDep = train.getDepartureTime();
        String oldArr = train.getArrivalTime();

        train.setTrainName(updatedTrain.getTrainName() != null ? updatedTrain.getTrainName().trim() : null);
        train.setSource(updatedTrain.getSource() != null ? updatedTrain.getSource().trim() : null);
        train.setDestination(updatedTrain.getDestination() != null ? updatedTrain.getDestination().trim() : null);
        train.setTotalSeats(updatedTrain.getTotalSeats());
        train.setAvailableSeats(updatedTrain.getAvailableSeats());
        train.setFare(updatedTrain.getFare());

        if (updatedTrain.getTatkalQuota() != null) {
            train.setTatkalQuota(Math.max(0, updatedTrain.getTatkalQuota()));
        }
        if (updatedTrain.getTatkalAvailable() != null) {
            int maxQuota = train.getTatkalQuota() != null ? train.getTatkalQuota() : 0;
            train.setTatkalAvailable(Math.min(maxQuota, Math.max(0, updatedTrain.getTatkalAvailable())));
        }
        if (updatedTrain.getDepartureTime() != null && !updatedTrain.getDepartureTime().isBlank()) {
            train.setDepartureTime(updatedTrain.getDepartureTime().trim());
        }
        if (updatedTrain.getArrivalTime() != null && !updatedTrain.getArrivalTime().isBlank()) {
            train.setArrivalTime(updatedTrain.getArrivalTime().trim());
        }
        if (updatedTrain.getDurationMinutes() != null && updatedTrain.getDurationMinutes() > 0) {
            train.setDurationMinutes(updatedTrain.getDurationMinutes());
        } else if (!java.util.Objects.equals(oldDep, train.getDepartureTime())
                || !java.util.Objects.equals(oldArr, train.getArrivalTime())) {
            train.setDurationMinutes(computeDurationMinutes(
                    parseTime(train.getDepartureTime(), LocalTime.of(8, 0)),
                    parseTime(train.getArrivalTime(), LocalTime.of(16, 30))));
        }
        if (updatedTrain.getDistanceKm() != null && updatedTrain.getDistanceKm() > 0) {
            train.setDistanceKm(updatedTrain.getDistanceKm());
        }
        if (updatedTrain.getTrainType() != null && !updatedTrain.getTrainType().isBlank()) {
            train.setTrainType(updatedTrain.getTrainType().trim().toUpperCase());
        }
        if (updatedTrain.getRunsOnDays() != null && !updatedTrain.getRunsOnDays().isBlank()) {
            train.setRunsOnDays(updatedTrain.getRunsOnDays().trim().toUpperCase());
        }
        if (updatedTrain.getAvailableClasses() != null && !updatedTrain.getAvailableClasses().isBlank()) {
            train.setAvailableClasses(updatedTrain.getAvailableClasses().trim().toUpperCase());
        }
        if (updatedTrain.getIntermediateStations() != null) {
            train.setIntermediateStations(updatedTrain.getIntermediateStations().trim());
        }

        applyScheduleAndQuotaDefaults(train, false);
        Train saved = trainRepository.save(train);
        pricing().enrichTrainPricing(saved, saved.getSource(), saved.getDestination(), null);
        if (demandEventConsumer != null) {
            demandEventConsumer.publishTrainInventoryUpdated(saved, "TRAIN_UPDATED");
        }
        return saved;
    }

    public void deleteTrain(String trainNumber) {
        String number = trainNumber != null ? trainNumber.trim() : "";
        Train train = trainRepository.findByTrainNumber(number)
                .orElseThrow(() -> new TrainNotFoundException("Train not found with number: " + trainNumber));
        trainRepository.delete(train);
    }

    @Transactional
    public Train decreaseSeat(String trainNumber) {
        return decreaseSeat(trainNumber, 1);
    }

    @Transactional
    public Train decreaseSeat(String trainNumber, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Seat count must be greater than zero");
        }

        Train train = findForUpdate(trainNumber);

        if (train.getAvailableSeats() == null || train.getAvailableSeats() <= 0) {
            throw new InsufficientSeatsException("No seats available on train: " + trainNumber);
        }

        if (train.getAvailableSeats() < count) {
            throw new InsufficientSeatsException("Not enough seats available. Requested: " + count
                    + ", Available: " + train.getAvailableSeats());
        }

        train.setAvailableSeats(train.getAvailableSeats() - count);
        Train saved = trainRepository.save(train);
        pricing().enrichTrainPricing(saved, saved.getSource(), saved.getDestination(), null);
        if (demandEventConsumer != null) {
            demandEventConsumer.publishTrainInventoryUpdated(saved, "SEATS_DECREASED");
        }
        return saved;
    }

    @Transactional
    public Train increaseSeat(String trainNumber) {
        return increaseSeat(trainNumber, 1);
    }

    @Transactional
    public Train increaseSeat(String trainNumber, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Seat count must be greater than zero");
        }

        Train train = findForUpdate(trainNumber);

        int newAvailable = (train.getAvailableSeats() != null ? train.getAvailableSeats() : 0) + count;
        if (train.getTotalSeats() != null && newAvailable > train.getTotalSeats()) {
            newAvailable = train.getTotalSeats();
        }

        train.setAvailableSeats(newAvailable);
        Train saved = trainRepository.save(train);
        pricing().enrichTrainPricing(saved, saved.getSource(), saved.getDestination(), null);
        if (demandEventConsumer != null) {
            demandEventConsumer.publishTrainInventoryUpdated(saved, "SEATS_INCREASED");
        }
        return saved;
    }

    @Transactional
    public Train decreaseTatkalSeat(String trainNumber, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Tatkal seat count must be greater than zero");
        }

        Train train = findForUpdate(trainNumber);
        int available = train.getTatkalAvailable() != null ? train.getTatkalAvailable() : 0;

        if (available <= 0) {
            throw new InsufficientSeatsException("No Tatkal quota seats available on train: " + trainNumber);
        }
        if (available < count) {
            throw new InsufficientSeatsException("Not enough Tatkal seats available. Requested: "
                    + count + ", Available: " + available);
        }

        train.setTatkalAvailable(available - count);
        Train saved = trainRepository.save(train);
        pricing().enrichTrainPricing(saved, saved.getSource(), saved.getDestination(), null);
        if (demandEventConsumer != null) {
            demandEventConsumer.publishTrainInventoryUpdated(saved, "TATKAL_DECREASED");
        }
        return saved;
    }

    @Transactional
    public Train increaseTatkalSeat(String trainNumber, int count) {
        if (count <= 0) {
            throw new IllegalArgumentException("Tatkal seat count must be greater than zero");
        }

        Train train = findForUpdate(trainNumber);
        int current = train.getTatkalAvailable() != null ? train.getTatkalAvailable() : 0;
        int quota = train.getTatkalQuota() != null ? train.getTatkalQuota() : current + count;
        int updated = Math.min(quota, current + count);

        train.setTatkalAvailable(updated);
        Train saved = trainRepository.save(train);
        pricing().enrichTrainPricing(saved, saved.getSource(), saved.getDestination(), null);
        if (demandEventConsumer != null) {
            demandEventConsumer.publishTrainInventoryUpdated(saved, "TATKAL_INCREASED");
        }
        return saved;
    }

    public TrainStatusDTO getLiveStatus(String trainNumber) {
        return getLiveStatus(trainNumber, null);
    }

    public TrainStatusDTO getLiveStatus(String trainNumber, LocalDate journeyDate) {
        String number = trainNumber != null ? trainNumber.trim() : "";
        if (number.isEmpty()) {
            throw new IllegalArgumentException("Train number cannot be empty");
        }

        Train localTrain = trainRepository.findByTrainNumber(number).orElse(null);

        boolean lokoAttempted = lokoLiveStatusClient != null && lokoLiveStatusClient.isEnabled();
        if (lokoAttempted) {
            var liveStatus = lokoLiveStatusClient.fetchLiveStatus(number, journeyDate, localTrain);
            if (liveStatus.isPresent()) {
                return liveStatus.get();
            }
        }

        if (localTrain == null) {
            throw new TrainNotFoundException("Train not found with number: " + trainNumber);
        }

        return buildSimulatedLiveStatus(localTrain, journeyDate, lokoAttempted);
    }

    private TrainStatusDTO buildSimulatedLiveStatus(Train train, LocalDate journeyDate, boolean lokoFallback) {
        LocalTime now = LocalTime.now();

        LocalTime dep = parseTime(train.getDepartureTime(), LocalTime.of(8, 0));
        int durationMins = (train.getDurationMinutes() != null && train.getDurationMinutes() > 0)
                ? train.getDurationMinutes()
                : computeDurationMinutes(dep, parseTime(train.getArrivalTime(), LocalTime.of(16, 30)));
        int totalDistance = (train.getDistanceKm() != null && train.getDistanceKm() > 0)
                ? train.getDistanceKm()
                : 450;

        int hash = Math.abs(train.getTrainNumber().hashCode());
        int delayMinutes = (hash % 4 == 0) ? 0 : (hash % 22) + 3;

        int elapsedMinutes = computeElapsedSinceDeparture(dep, now);
        int percentage;
        String liveState;

        if (elapsedMinutes < 0) {
            percentage = 0;
            liveState = "NOT_STARTED";
        } else if (elapsedMinutes >= durationMins) {
            percentage = 100;
            liveState = "ARRIVED";
        } else {
            percentage = Math.max(5, Math.min(96, (elapsedMinutes * 100) / Math.max(1, durationMins)));
            liveState = delayMinutes == 0 ? "ON_TIME" : "DELAYED";
        }

        List<String> stationNames = buildRouteStations(train);
        int stopCount = stationNames.size();
        int currentIdx = percentage == 0 ? 0
                : (percentage == 100 ? stopCount - 1 : Math.min(stopCount - 2, Math.max(1, (percentage * (stopCount - 1)) / 100)));

        List<StationStopDTO> stops = new ArrayList<>();
        for (int i = 0; i < stopCount; i++) {
            double ratio = (double) i / Math.max(1, stopCount - 1);
            int legMinutes = (int) Math.round(durationMins * ratio);
            LocalTime scheduled = dep.plusMinutes(legMinutes);
            LocalTime estimated = scheduled.plusMinutes(i == 0 ? 0 : delayMinutes);
            int legDist = (int) Math.round(totalDistance * ratio);
            int platform = ((hash + i) % 8) + 1;

            String stopStatus;
            if (percentage == 0) {
                stopStatus = i == 0 ? "CURRENT" : "UPCOMING";
            } else if (percentage == 100) {
                stopStatus = i == stopCount - 1 ? "CURRENT" : "PASSED";
            } else if (i < currentIdx) {
                stopStatus = "PASSED";
            } else if (i == currentIdx) {
                stopStatus = "CURRENT";
            } else {
                stopStatus = "UPCOMING";
            }

            StationStopDTO stop = new StationStopDTO(
                    catalog().canonicalDisplayName(stationNames.get(i)),
                    scheduled.format(TIME_FMT),
                    estimated.format(TIME_FMT),
                    legDist,
                    platform,
                    stopStatus);
            stop.setStationCode(catalog().resolveStationCode(stationNames.get(i)));
            stop.setDelayMinutes(i == 0 || percentage == 0 ? 0 : delayMinutes);
            stops.add(stop);
        }

        String currentRaw = stationNames.get(currentIdx);
        String nextRaw = currentIdx + 1 < stopCount ? stationNames.get(currentIdx + 1) : train.getDestination();

        TrainStatusDTO dto = new TrainStatusDTO();
        dto.setTrainNumber(train.getTrainNumber());
        dto.setTrainName(train.getTrainName());
        dto.setTrainType(train.getTrainType() != null ? train.getTrainType() : "EXPRESS");
        dto.setStatus(liveState);
        dto.setDelayMinutes(percentage == 0 ? 0 : delayMinutes);
        dto.setCurrentStation(catalog().canonicalDisplayName(currentRaw));
        dto.setCurrentStationCode(catalog().resolveStationCode(currentRaw));
        dto.setNextStation(catalog().canonicalDisplayName(nextRaw));
        dto.setNextStationCode(catalog().resolveStationCode(nextRaw));
        dto.setSource(train.getSource());
        dto.setSourceCode(catalog().resolveStationCode(train.getSource()));
        dto.setDestination(train.getDestination());
        dto.setDestinationCode(catalog().resolveStationCode(train.getDestination()));
        dto.setDepartureTime(train.getDepartureTime() != null ? train.getDepartureTime() : "08:00");
        dto.setArrivalTime(train.getArrivalTime() != null ? train.getArrivalTime() : "16:30");
        dto.setPercentageComplete(percentage);
        dto.setPlatformNumber(((hash + currentIdx) % 8) + 1);
        dto.setLastUpdated(now.format(TIME_FMT));
        dto.setJourneyDate((journeyDate != null ? journeyDate : LocalDate.now()).toString());
        dto.setDataSource(lokoFallback ? "SIMULATED_FALLBACK" : "SIMULATED");
        dto.setDistanceCoveredKm((int) Math.round(totalDistance * (percentage / 100.0)));
        dto.setTotalDistanceKm(totalDistance);
        dto.setStatusNote(lokoFallback
                ? "Live online feed unavailable for this date; showing local schedule estimate"
                : "Local schedule estimate");
        dto.setStops(stops);
        return dto;
    }

    @Transactional
    public List<Train> seedDemoFleet() {
        List<Train> seeds = List.of(
                createSeed("11652", "Singrauli Jabalpur Intercity", "Singrauli (SGRL)", "Jabalpur (JBP)", 420, 145, 260.0,
                        60, 28, "04:45", "11:30", 405, 358, "EXPRESS", "SL,3A,2A,CC",
                        "Bargawan,Beohari,Katni,Sihora Road"),
                createSeed("11448", "Shaktipunj Express", "Dhanbad (DHN)", "Jabalpur (JBP)", 640, 88, 480.0,
                        80, 16, "17:40", "14:25", 1245, 875, "EXPRESS", "SL,3A,2A,1A",
                        "Gomoh,Barkakana,Chopan,Singrauli,Beohari,Katni,Sihora Road"),
                createSeed("12951", "Mumbai Rajdhani", "New Delhi", "Mumbai Central", 360, 142, 2150.0,
                        60, 28, "16:55", "08:35", 940, 1386, "RAJDHANI", "SL,3A,2A,1A", "Kota,Vadodara,Surat"),
                createSeed("12002", "Bhopal Shatabdi", "New Delhi", "Rani Kamalapati", 312, 120, 1350.0,
                        48, 22, "06:00", "14:25", 505, 701, "SHATABDI", "CC,1A", "Agra Cantt,Gwalior,Jhansi"),
                createSeed("22436", "Vande Bharat Exp", "New Delhi", "Varanasi", 390, 95, 1750.0,
                        60, 19, "06:00", "14:00", 480, 759, "VANDE_BHARAT", "CC,1A", "Kanpur Central,Prayagraj"),
                createSeed("12627", "Karnataka Express", "Bengaluru", "New Delhi", 504, 188, 880.0,
                        96, 44, "19:20", "09:00", 2260, 2368, "SUPERFAST", "SL,3A,2A,1A",
                        "Secunderabad,Nagpur,Bhopal,Agra Cantt"),
                createSeed("12840", "Howrah Chennai Mail", "Chennai", "Howrah", 576, 210, 690.0,
                        108, 36, "19:15", "22:50", 1655, 1661, "EXPRESS", "SL,3A,2A",
                        "Vijayawada,Visakhapatnam,Bhubaneswar"),
                createSeed("12260", "Sealdah Duronto", "New Delhi", "Kolkata", 420, 164, 1490.0,
                        72, 30, "19:45", "12:45", 1020, 1453, "DURONTO", "SL,3A,2A,1A", "Kanpur Central,Dhanbad")
        );

        List<Train> added = new ArrayList<>();
        for (Train seed : seeds) {
            if (trainRepository.findByTrainNumber(seed.getTrainNumber()).isEmpty()) {
                added.add(trainRepository.save(seed));
            }
        }
        return added.isEmpty() ? getAllTrains() : added;
    }

    private Train findForUpdate(String trainNumber) {
        String number = trainNumber != null ? trainNumber.trim() : "";
        return trainRepository.findWithLockByTrainNumber(number)
                .or(() -> trainRepository.findByTrainNumber(number))
                .orElseThrow(() -> new TrainNotFoundException("Train not found with number: " + trainNumber));
    }

    private void normalizeTrainFields(Train train) {
        if (train.getTrainNumber() != null) train.setTrainNumber(train.getTrainNumber().trim());
        if (train.getTrainName() != null) train.setTrainName(train.getTrainName().trim());
        if (train.getSource() != null) train.setSource(train.getSource().trim());
        if (train.getDestination() != null) train.setDestination(train.getDestination().trim());
        if (train.getIntermediateStations() != null) train.setIntermediateStations(train.getIntermediateStations().trim());
    }

    private void applyScheduleAndQuotaDefaults(Train train, boolean isNew) {
        if (train.getDepartureTime() == null || train.getDepartureTime().isBlank()) {
            train.setDepartureTime("08:00");
        }
        if (train.getArrivalTime() == null || train.getArrivalTime().isBlank()) {
            train.setArrivalTime("16:30");
        }
        if (train.getDurationMinutes() == null || train.getDurationMinutes() <= 0) {
            train.setDurationMinutes(computeDurationMinutes(
                    parseTime(train.getDepartureTime(), LocalTime.of(8, 0)),
                    parseTime(train.getArrivalTime(), LocalTime.of(16, 30))));
        }
        if (train.getDistanceKm() == null || train.getDistanceKm() <= 0) {
            train.setDistanceKm(450);
        }
        if (train.getTrainType() == null || train.getTrainType().isBlank()) {
            train.setTrainType("EXPRESS");
        }
        if (train.getRunsOnDays() == null || train.getRunsOnDays().isBlank()) {
            train.setRunsOnDays("DAILY");
        }
        if (train.getAvailableClasses() == null || train.getAvailableClasses().isBlank()) {
            train.setAvailableClasses("SL,3A,2A,1A,CC");
        }
        if (train.getTatkalQuota() == null) {
            int computedQuota = train.getTotalSeats() != null ? Math.max(10, train.getTotalSeats() / 5) : 20;
            train.setTatkalQuota(computedQuota);
            if (train.getTatkalAvailable() == null) {
                train.setTatkalAvailable(computedQuota);
            }
        } else if (isNew && train.getTatkalAvailable() == null) {
            train.setTatkalAvailable(train.getTatkalQuota());
        }
    }

    private List<String> buildRouteStations(Train train) {
        List<String> list = new ArrayList<>();
        list.add(train.getSource());
        if (train.getIntermediateStations() != null && !train.getIntermediateStations().isBlank()) {
            for (String stop : train.getIntermediateStations().split(",")) {
                if (!stop.isBlank()) {
                    list.add(stop.trim());
                }
            }
        } else {
            list.add(train.getSource() + " Jn");
            list.add("Central Halt");
            list.add(train.getDestination() + " Cantt");
        }
        list.add(train.getDestination());
        return list;
    }

    private LocalTime parseTime(String raw, LocalTime fallback) {
        try {
            if (raw != null && !raw.isBlank()) {
                return LocalTime.parse(raw.trim(), TIME_FMT);
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private int computeDurationMinutes(LocalTime dep, LocalTime arr) {
        long mins = Duration.between(dep, arr).toMinutes();
        if (mins <= 0) {
            mins += 24 * 60;
        }
        return (int) mins;
    }

    private int computeElapsedSinceDeparture(LocalTime dep, LocalTime now) {
        int depMins = dep.getHour() * 60 + dep.getMinute();
        int nowMins = now.getHour() * 60 + now.getMinute();
        return nowMins - depMins;
    }

    private Train createSeed(
            String num, String name, String src, String dst,
            int total, int avail, double fare, int tQuota, int tAvail,
            String dep, String arr, int dur, int dist, String type,
            String classes, String stops) {
        Train t = new Train();
        t.setTrainNumber(num);
        t.setTrainName(name);
        t.setSource(src);
        t.setDestination(dst);
        t.setTotalSeats(total);
        t.setAvailableSeats(avail);
        t.setFare(fare);
        t.setTatkalQuota(tQuota);
        t.setTatkalAvailable(tAvail);
        t.setDepartureTime(dep);
        t.setArrivalTime(arr);
        t.setDurationMinutes(dur);
        t.setDistanceKm(dist);
        t.setTrainType(type);
        t.setRunsOnDays("DAILY");
        t.setAvailableClasses(classes);
        t.setIntermediateStations(stops);
        return t;
    }
}
