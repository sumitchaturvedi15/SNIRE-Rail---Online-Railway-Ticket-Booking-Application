package com.railwayBooking.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.railwayBooking.DTO.StationStopDTO;
import com.railwayBooking.DTO.TrainStatusDTO;
import com.railwayBooking.Entity.Train;

/**
 * Fetches live Indian Railways running status from the Loko public API
 * (https://lokox.devh.in) with short-lived caching and multi-provider fallback.
 */
@Service
public class LokoLiveStatusClient {

    private static final Logger log = LoggerFactory.getLogger(LokoLiveStatusClient.class);
    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final RestClient restClient;
    private final StationCatalogService stationCatalogService;
    private final boolean enabled;
    private final String primaryProvider;
    private final long cacheSeconds;

    private final Map<String, CachedEntry> cache = new ConcurrentHashMap<>();

    @Autowired
    public LokoLiveStatusClient(
            StationCatalogService stationCatalogService,
            @Value("${loko.api.enabled:true}") boolean enabled,
            @Value("${loko.api.base-url:https://lokox.devh.in}") String baseUrl,
            @Value("${loko.api.provider:ixigo}") String primaryProvider,
            @Value("${loko.api.cache-seconds:60}") long cacheSeconds,
            @Value("${loko.api.timeout-ms:8000}") int timeoutMs) {
        this.stationCatalogService = stationCatalogService != null ? stationCatalogService : new StationCatalogService();
        this.enabled = enabled;
        this.primaryProvider = (primaryProvider != null && !primaryProvider.isBlank()) ? primaryProvider.trim() : "ixigo";
        this.cacheSeconds = Math.max(0, cacheSeconds);

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        int safeTimeout = Math.max(1500, timeoutMs);
        requestFactory.setConnectTimeout(Math.min(safeTimeout, 4000));
        requestFactory.setReadTimeout(safeTimeout);

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl != null && !baseUrl.isBlank() ? baseUrl.trim() : "https://lokox.devh.in")
                .requestFactory(requestFactory)
                .build();
    }

    LokoLiveStatusClient(
            RestClient restClient,
            StationCatalogService stationCatalogService,
            boolean enabled,
            String primaryProvider,
            long cacheSeconds) {
        this.restClient = restClient;
        this.stationCatalogService = stationCatalogService != null ? stationCatalogService : new StationCatalogService();
        this.enabled = enabled;
        this.primaryProvider = primaryProvider != null ? primaryProvider : "ixigo";
        this.cacheSeconds = Math.max(0, cacheSeconds);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Optional<TrainStatusDTO> fetchLiveStatus(String trainNumber, LocalDate requestedDate, Train localTrain) {
        if (!enabled || trainNumber == null || trainNumber.isBlank()) {
            return Optional.empty();
        }
        String number = trainNumber.trim();

        if (requestedDate != null) {
            Optional<TrainStatusDTO> result = fetchForDate(number, requestedDate);
            result.ifPresent(dto -> enrichFromLocalTrain(dto, localTrain));
            return result;
        }

        // Auto-date mode: check today first; if not started or absent today, check yesterday's active overnight run.
        LocalDate today = LocalDate.now(IST_ZONE);
        Optional<TrainStatusDTO> todayOpt = fetchForDate(number, today);

        if (todayOpt.isPresent() && isActivelyRunningOrArrived(todayOpt.get())) {
            TrainStatusDTO dto = todayOpt.get();
            enrichFromLocalTrain(dto, localTrain);
            return Optional.of(dto);
        }

        LocalDate yesterday = today.minusDays(1);
        Optional<TrainStatusDTO> yesterdayOpt = fetchForDate(number, yesterday);
        if (yesterdayOpt.isPresent() && isInProgress(yesterdayOpt.get())) {
            TrainStatusDTO dto = yesterdayOpt.get();
            enrichFromLocalTrain(dto, localTrain);
            return Optional.of(dto);
        }

        Optional<TrainStatusDTO> chosen = todayOpt.isPresent() ? todayOpt : yesterdayOpt;
        chosen.ifPresent(dto -> enrichFromLocalTrain(dto, localTrain));
        return chosen;
    }

    private Optional<TrainStatusDTO> fetchForDate(String trainNumber, LocalDate date) {
        String cacheKey = trainNumber + "|" + date;
        CachedEntry cached = cache.get(cacheKey);
        Instant now = Instant.now();
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.status().map(this::copyDto);
        }

        Optional<TrainStatusDTO> fetched = queryProviders(trainNumber, date);
        if (cacheSeconds > 0) {
            cache.put(cacheKey, new CachedEntry(fetched, now.plusSeconds(cacheSeconds)));
        }
        return fetched.map(this::copyDto);
    }

    private Optional<TrainStatusDTO> queryProviders(String trainNumber, LocalDate date) {
        List<String> providers = "wimt".equalsIgnoreCase(primaryProvider)
                ? List.of("wimt", "ixigo")
                : List.of(primaryProvider, "wimt");

        for (String provider : providers) {
            Optional<JsonNode> raw = postLiveStatusRaw(trainNumber, date, provider);
            if (raw.isEmpty()) {
                continue;
            }
            Optional<TrainStatusDTO> parsed = "wimt".equalsIgnoreCase(provider)
                    ? parseWimtResponse(trainNumber, date, raw.get())
                    : parseIxigoResponse(trainNumber, date, raw.get());
            if (parsed.isPresent()) {
                return parsed;
            }
        }
        return Optional.empty();
    }

    protected Optional<JsonNode> postLiveStatusRaw(String trainNumber, LocalDate date, String provider) {
        try {
            Map<String, String> payload = Map.of(
                    "train_number", trainNumber,
                    "date", date.toString(),
                    "provider", provider);

            JsonNode response = restClient.post()
                    .uri("/api/v1/train/live/status")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);

            return Optional.ofNullable(response);
        } catch (Exception ex) {
            log.debug("Loko live status request failed for train {} date {} provider {}: {}",
                    trainNumber, date, provider, ex.getMessage());
            return Optional.empty();
        }
    }

    Optional<TrainStatusDTO> parseIxigoResponse(String trainNumber, LocalDate date, JsonNode root) {
        if (root == null) {
            return Optional.empty();
        }
        JsonNode data = root.path("data");
        if (data.isMissingNode() || data.isNull()) {
            return Optional.empty();
        }
        JsonNode rawStations = data.path("stations");
        if (!rawStations.isArray() || rawStations.isEmpty()) {
            return Optional.empty();
        }

        String curStnCode = textOrEmpty(data, "curStn").toUpperCase(Locale.ROOT);
        String curStnName = cleanStationName(textOrEmpty(data, "curStnName"));
        boolean departed = data.path("departed").asBoolean(false);
        boolean terminated = data.path("terminated").asBoolean(false);

        List<JsonNode> selectedNodes = selectRelevantStops(rawStations, curStnCode);
        if (selectedNodes.isEmpty()) {
            return Optional.empty();
        }

        int currentIdx = resolveIxigoCurrentIndex(selectedNodes, curStnCode, departed, terminated);

        List<StationStopDTO> stops = new ArrayList<>(selectedNodes.size());
        boolean allCancelled = true;
        int cancelledCount = 0;

        for (int i = 0; i < selectedNodes.size(); i++) {
            JsonNode node = selectedNodes.get(i);
            String stnCode = textOrEmpty(node, "stnCode").toUpperCase(Locale.ROOT);
            String stnName = cleanStationName(textOrEmpty(node, "stnName"));
            if (stnName.isEmpty()) {
                stnName = stationCatalogService.resolveStationNameByCode(stnCode);
            }

            String schArr = textOrEmpty(node, "schArrTime");
            String schDep = textOrEmpty(node, "schDepTime");
            String actArr = textOrEmpty(node, "actArr");
            String actDep = textOrEmpty(node, "actDep");

            String scheduledTime = firstNonBlank(schArr, schDep, "--:--");
            String estimatedTime = firstNonBlank(actArr, actDep, scheduledTime);
            String scheduledDep = firstNonBlank(schDep, schArr, "--:--");
            String estimatedDep = firstNonBlank(actDep, actArr, scheduledDep);

            int delayArr = node.path("delayArr").asInt(0);
            int delayDep = node.path("delayDep").asInt(0);
            int stopDelay = delayArr != 0 ? delayArr : delayDep;
            int distance = (int) Math.round(node.path("distance").asDouble(0));
            int platform = node.path("pfNo").asInt(0);
            int haltMins = node.path("haltMins").asInt(0);
            boolean stoppingStn = node.path("stoppingStn").asBoolean(true);
            boolean cancelled = node.path("cancelled").asBoolean(false);
            boolean diverted = node.path("diverted").asBoolean(false);

            if (!cancelled) {
                allCancelled = false;
            } else {
                cancelledCount++;
            }

            String stopStatus = computeStopStatus(i, currentIdx, departed, terminated);

            StationStopDTO stop = new StationStopDTO(
                    stnName,
                    scheduledTime,
                    estimatedTime,
                    distance,
                    platform,
                    stopStatus);
            stop.setStationCode(stnCode);
            stop.setScheduledDeparture(scheduledDep);
            stop.setEstimatedDeparture(estimatedDep);
            stop.setDelayMinutes(stopDelay);
            stop.setHaltMinutes(haltMins);
            stop.setStoppingStation(stoppingStn);
            stop.setCancelled(cancelled);
            stop.setDiverted(diverted);
            stops.add(stop);
        }

        StationStopDTO firstStop = stops.get(0);
        StationStopDTO lastStop = stops.get(stops.size() - 1);
        StationStopDTO currentStop = stops.get(currentIdx);
        StationStopDTO nextStop = findNextScheduledStop(stops, currentIdx, lastStop);

        int totalDistanceKm = Math.max(0, lastStop.getDistanceKm());
        int distanceCoveredKm = !departed ? 0 : (terminated ? totalDistanceKm : Math.max(0, currentStop.getDistanceKm()));

        int percentage;
        if (!departed) {
            percentage = 0;
        } else if (terminated) {
            percentage = 100;
        } else if (totalDistanceKm > 0) {
            percentage = Math.max(2, Math.min(98, (int) Math.round(distanceCoveredKm * 100.0 / totalDistanceKm)));
        } else {
            percentage = Math.max(2, Math.min(98, (currentIdx * 100) / Math.max(1, stops.size() - 1)));
        }

        int totalLateMins = departed ? data.path("totalLateMins").asInt(0) : 0;
        String liveState;
        if (allCancelled) {
            liveState = "CANCELLED";
        } else if (terminated) {
            liveState = "ARRIVED";
        } else if (!departed) {
            liveState = "NOT_STARTED";
        } else if (totalLateMins > 0) {
            liveState = "DELAYED";
        } else {
            liveState = "ON_TIME";
        }

        int currentPlatform = currentStop.getPlatformNumber();
        if (currentPlatform <= 0 && nextStop.getPlatformNumber() > 0) {
            currentPlatform = nextStop.getPlatformNumber();
        }

        String rawTrainName = cleanStationName(textOrEmpty(data, "trainName"));
        String startDateText = textOrEmpty(data, "startDate");

        TrainStatusDTO dto = new TrainStatusDTO();
        dto.setTrainNumber(trainNumber);
        dto.setTrainName(!rawTrainName.isEmpty() ? rawTrainName : "Train " + trainNumber);
        dto.setTrainType(inferTrainType(rawTrainName));
        dto.setStatus(liveState);
        dto.setDelayMinutes(totalLateMins);
        dto.setCurrentStation(!curStnName.isEmpty() ? curStnName : currentStop.getStationName());
        dto.setCurrentStationCode(!curStnCode.isEmpty() ? curStnCode : currentStop.getStationCode());
        dto.setNextStation(terminated ? lastStop.getStationName() : nextStop.getStationName());
        dto.setNextStationCode(terminated ? lastStop.getStationCode() : nextStop.getStationCode());
        dto.setSource(formatStationDisplay(firstStop.getStationName(), firstStop.getStationCode()));
        dto.setSourceCode(firstStop.getStationCode());
        dto.setDestination(formatStationDisplay(lastStop.getStationName(), lastStop.getStationCode()));
        dto.setDestinationCode(lastStop.getStationCode());
        dto.setDepartureTime(firstNonBlank(firstStop.getScheduledDeparture(), firstStop.getScheduledTime(), "--:--"));
        dto.setArrivalTime(firstNonBlank(lastStop.getScheduledTime(), lastStop.getScheduledDeparture(), "--:--"));
        dto.setPercentageComplete(percentage);
        dto.setPlatformNumber(Math.max(0, currentPlatform));
        dto.setLastUpdated(firstNonBlank(textOrEmpty(data, "lastUpdated"), "Live"));
        dto.setJourneyDate(date.toString());
        dto.setDataSource("LOKO_IXIGO");
        dto.setDistanceCoveredKm(distanceCoveredKm);
        dto.setTotalDistanceKm(totalDistanceKm);

        if (data.path("latitude").isNumber() && data.path("longitude").isNumber()) {
            dto.setLatitude(data.path("latitude").asDouble());
            dto.setLongitude(data.path("longitude").asDouble());
        }
        if (data.path("speed").isNumber()) {
            dto.setSpeedKmph(data.path("speed").asInt());
        }
        if (data.path("distanceFromCurrentStation").isNumber()) {
            dto.setDistanceFromCurrentStationKm(data.path("distanceFromCurrentStation").asDouble());
        }

        StringBuilder note = new StringBuilder("Live feed via Loko (ixigo)");
        if (!startDateText.isEmpty()) {
            note.append(" · Started ").append(startDateText);
        }
        if (!departed && !allCancelled) {
            note.append(" · Scheduled to depart from ").append(firstStop.getStationName());
        } else if (cancelledCount > 0 && !allCancelled) {
            note.append(" · ").append(cancelledCount).append(" stop(s) marked cancelled");
        }
        dto.setStatusNote(note.toString());
        dto.setStops(stops);
        return Optional.of(dto);
    }

    Optional<TrainStatusDTO> parseWimtResponse(String trainNumber, LocalDate date, JsonNode root) {
        if (root == null) {
            return Optional.empty();
        }
        JsonNode schedule = root.path("days_schedule");
        if (!schedule.isArray() || schedule.isEmpty()) {
            return Optional.empty();
        }

        String curStnCode = textOrEmpty(root, "curStn").toUpperCase(Locale.ROOT);
        List<JsonNode> selectedNodes = new ArrayList<>();
        for (JsonNode node : schedule) {
            boolean stopsHere = node.path("stops").asBoolean(true);
            String code = textOrEmpty(node, "station_code").toUpperCase(Locale.ROOT);
            if (stopsHere || (!curStnCode.isEmpty() && curStnCode.equals(code))) {
                selectedNodes.add(node);
            }
        }
        if (selectedNodes.size() < 2) {
            selectedNodes.clear();
            schedule.forEach(selectedNodes::add);
        }
        if (selectedNodes.isEmpty()) {
            return Optional.empty();
        }

        int currentIdx = 0;
        boolean anyDeparted = false;
        for (int i = 0; i < selectedNodes.size(); i++) {
            JsonNode n = selectedNodes.get(i);
            if (n.path("departed").asBoolean(false)) {
                anyDeparted = true;
            }
            if (!curStnCode.isEmpty() && curStnCode.equalsIgnoreCase(textOrEmpty(n, "station_code"))) {
                currentIdx = i;
            }
        }

        boolean terminated = anyDeparted && currentIdx == selectedNodes.size() - 1
                && selectedNodes.get(currentIdx).path("departed").asBoolean(false);

        List<StationStopDTO> stops = new ArrayList<>(selectedNodes.size());
        for (int i = 0; i < selectedNodes.size(); i++) {
            JsonNode n = selectedNodes.get(i);
            String code = textOrEmpty(n, "station_code").toUpperCase(Locale.ROOT);
            String name = stationCatalogService.resolveStationNameByCode(code);

            String schArr = textOrEmpty(n, "sch_arrival_time");
            String schDep = textOrEmpty(n, "sch_departure_time");
            String actArr = textOrEmpty(n, "actual_arrival_time");
            String actDep = textOrEmpty(n, "actual_departure_time");

            String scheduledTime = firstNonBlank(schArr, schDep, "--:--");
            String estimatedTime = firstNonBlank(actArr, actDep, scheduledTime);
            String scheduledDep = firstNonBlank(schDep, schArr, "--:--");
            String estimatedDep = firstNonBlank(actDep, actArr, scheduledDep);

            int delayArr = (int) Math.round(n.path("delay_in_arrival").asDouble(0));
            int delayDep = (int) Math.round(n.path("delay_in_departure").asDouble(0));
            int stopDelay = delayArr != 0 ? delayArr : delayDep;
            int distance = (int) Math.round(n.path("distance").asDouble(0));
            int platform = parsePlatform(textOrEmpty(n, "platform"));
            boolean stoppingStn = n.path("stops").asBoolean(true);

            String stopStatus = computeStopStatus(i, currentIdx, anyDeparted, terminated);
            StationStopDTO stop = new StationStopDTO(name, scheduledTime, estimatedTime, distance, platform, stopStatus);
            stop.setStationCode(code);
            stop.setScheduledDeparture(scheduledDep);
            stop.setEstimatedDeparture(estimatedDep);
            stop.setDelayMinutes(stopDelay);
            stop.setStoppingStation(stoppingStn);
            stops.add(stop);
        }

        StationStopDTO firstStop = stops.get(0);
        StationStopDTO lastStop = stops.get(stops.size() - 1);
        StationStopDTO currentStop = stops.get(currentIdx);
        StationStopDTO nextStop = findNextScheduledStop(stops, currentIdx, lastStop);

        int totalDistanceKm = Math.max(0, lastStop.getDistanceKm());
        int distanceCoveredKm = !anyDeparted ? 0 : (terminated ? totalDistanceKm : Math.max(0, currentStop.getDistanceKm()));
        int percentage = !anyDeparted ? 0 : (terminated ? 100
                : (totalDistanceKm > 0
                        ? Math.max(2, Math.min(98, (int) Math.round(distanceCoveredKm * 100.0 / totalDistanceKm)))
                        : Math.max(2, Math.min(98, (currentIdx * 100) / Math.max(1, stops.size() - 1)))));

        int currentDelay = anyDeparted ? Math.max(0, currentStop.getDelayMinutes()) : 0;
        String liveState = terminated ? "ARRIVED"
                : (!anyDeparted ? "NOT_STARTED" : (currentDelay > 0 ? "DELAYED" : "ON_TIME"));

        String rawTrainName = cleanStationName(textOrEmpty(root, "train_name"));
        TrainStatusDTO dto = new TrainStatusDTO();
        dto.setTrainNumber(trainNumber);
        dto.setTrainName(!rawTrainName.isEmpty() ? rawTrainName : "Train " + trainNumber);
        dto.setTrainType(firstNonBlank(textOrEmpty(root, "train_type"), inferTrainType(rawTrainName)));
        dto.setStatus(liveState);
        dto.setDelayMinutes(currentDelay);
        dto.setCurrentStation(currentStop.getStationName());
        dto.setCurrentStationCode(currentStop.getStationCode());
        dto.setNextStation(terminated ? lastStop.getStationName() : nextStop.getStationName());
        dto.setNextStationCode(terminated ? lastStop.getStationCode() : nextStop.getStationCode());
        dto.setSource(formatStationDisplay(firstStop.getStationName(), firstStop.getStationCode()));
        dto.setSourceCode(firstStop.getStationCode());
        dto.setDestination(formatStationDisplay(lastStop.getStationName(), lastStop.getStationCode()));
        dto.setDestinationCode(lastStop.getStationCode());
        dto.setDepartureTime(firstNonBlank(firstStop.getScheduledDeparture(), firstStop.getScheduledTime(), "--:--"));
        dto.setArrivalTime(firstNonBlank(lastStop.getScheduledTime(), lastStop.getScheduledDeparture(), "--:--"));
        dto.setPercentageComplete(percentage);
        dto.setPlatformNumber(Math.max(0, currentStop.getPlatformNumber()));
        dto.setLastUpdated(firstNonBlank(textOrEmpty(root, "lastUpdateIsoDate"), "Live"));
        dto.setJourneyDate(date.toString());
        dto.setDataSource("LOKO_WIMT");
        dto.setDistanceCoveredKm(distanceCoveredKm);
        dto.setTotalDistanceKm(totalDistanceKm);
        if (root.path("lat").isNumber() && root.path("lng").isNumber()) {
            dto.setLatitude(root.path("lat").asDouble());
            dto.setLongitude(root.path("lng").asDouble());
        }
        dto.setStatusNote("Live feed via Loko (WIMT)");
        dto.setStops(stops);
        return Optional.of(dto);
    }

    private List<JsonNode> selectRelevantStops(JsonNode rawStations, String curStnCode) {
        List<JsonNode> selected = new ArrayList<>();
        for (JsonNode node : rawStations) {
            boolean stopping = node.path("stoppingStn").asBoolean(true);
            String stnCode = textOrEmpty(node, "stnCode").toUpperCase(Locale.ROOT);
            if (stopping || (!curStnCode.isEmpty() && curStnCode.equals(stnCode))) {
                selected.add(node);
            }
        }
        if (selected.size() < 2) {
            selected.clear();
            rawStations.forEach(selected::add);
        }
        return selected;
    }

    private int resolveIxigoCurrentIndex(List<JsonNode> nodes, String curStnCode, boolean departed, boolean terminated) {
        if (terminated) {
            return nodes.size() - 1;
        }
        if (!departed) {
            return 0;
        }
        if (!curStnCode.isEmpty()) {
            for (int i = 0; i < nodes.size(); i++) {
                if (curStnCode.equalsIgnoreCase(textOrEmpty(nodes.get(i), "stnCode"))) {
                    return i;
                }
            }
        }
        int lastTravelled = 0;
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).path("travelled").asBoolean(false) || nodes.get(i).path("arr").asBoolean(false)) {
                lastTravelled = i;
            }
        }
        return lastTravelled;
    }

    private String computeStopStatus(int idx, int currentIdx, boolean departed, boolean terminated) {
        if (terminated) {
            return idx == currentIdx ? "CURRENT" : "PASSED";
        }
        if (!departed) {
            return idx == 0 ? "CURRENT" : "UPCOMING";
        }
        if (idx < currentIdx) {
            return "PASSED";
        }
        return idx == currentIdx ? "CURRENT" : "UPCOMING";
    }

    private StationStopDTO findNextScheduledStop(List<StationStopDTO> stops, int currentIdx, StationStopDTO fallbackLast) {
        for (int i = currentIdx + 1; i < stops.size(); i++) {
            if (stops.get(i).isStoppingStation()) {
                return stops.get(i);
            }
        }
        return currentIdx + 1 < stops.size() ? stops.get(currentIdx + 1) : fallbackLast;
    }

    private void enrichFromLocalTrain(TrainStatusDTO dto, Train localTrain) {
        if (localTrain == null || dto == null) {
            return;
        }
        boolean defaultName = dto.getTrainName() == null || dto.getTrainName().isBlank()
                || dto.getTrainName().startsWith("Train ");
        if (defaultName && localTrain.getTrainName() != null && !localTrain.getTrainName().isBlank()) {
            dto.setTrainName(localTrain.getTrainName());
        }
        if (localTrain.getTrainType() != null && !localTrain.getTrainType().isBlank()) {
            dto.setTrainType(localTrain.getTrainType());
        }
    }

    private boolean isActivelyRunningOrArrived(TrainStatusDTO dto) {
        String s = dto.getStatus();
        return !"NOT_STARTED".equals(s);
    }

    private boolean isInProgress(TrainStatusDTO dto) {
        String s = dto.getStatus();
        return "ON_TIME".equals(s) || "DELAYED".equals(s) || "RUNNING".equals(s);
    }

    private TrainStatusDTO copyDto(TrainStatusDTO src) {
        TrainStatusDTO copy = new TrainStatusDTO();
        copy.setTrainNumber(src.getTrainNumber());
        copy.setTrainName(src.getTrainName());
        copy.setTrainType(src.getTrainType());
        copy.setStatus(src.getStatus());
        copy.setDelayMinutes(src.getDelayMinutes());
        copy.setCurrentStation(src.getCurrentStation());
        copy.setCurrentStationCode(src.getCurrentStationCode());
        copy.setNextStation(src.getNextStation());
        copy.setNextStationCode(src.getNextStationCode());
        copy.setSource(src.getSource());
        copy.setSourceCode(src.getSourceCode());
        copy.setDestination(src.getDestination());
        copy.setDestinationCode(src.getDestinationCode());
        copy.setDepartureTime(src.getDepartureTime());
        copy.setArrivalTime(src.getArrivalTime());
        copy.setPercentageComplete(src.getPercentageComplete());
        copy.setPlatformNumber(src.getPlatformNumber());
        copy.setLastUpdated(src.getLastUpdated());
        copy.setJourneyDate(src.getJourneyDate());
        copy.setDataSource(src.getDataSource());
        copy.setStatusNote(src.getStatusNote());
        copy.setDistanceCoveredKm(src.getDistanceCoveredKm());
        copy.setTotalDistanceKm(src.getTotalDistanceKm());
        copy.setLatitude(src.getLatitude());
        copy.setLongitude(src.getLongitude());
        copy.setSpeedKmph(src.getSpeedKmph());
        copy.setDistanceFromCurrentStationKm(src.getDistanceFromCurrentStationKm());
        copy.setStops(src.getStops() != null ? List.copyOf(src.getStops()) : List.of());
        return copy;
    }

    private String inferTrainType(String name) {
        String upper = name != null ? name.toUpperCase(Locale.ROOT) : "";
        if (upper.contains("VANDE")) return "VANDE_BHARAT";
        if (upper.contains("RAJDHANI") || upper.contains("TEJAS RAJ")) return "RAJDHANI";
        if (upper.contains("SHATABDI")) return "SHATABDI";
        if (upper.contains("DURONTO")) return "DURONTO";
        if (upper.contains("SUPERFAST") || upper.contains("SF")) return "SUPERFAST";
        return "EXPRESS";
    }

    private int parsePlatform(String raw) {
        if (raw == null || raw.isBlank()) return 0;
        String digits = raw.replaceAll("[^0-9]", "");
        if (digits.isEmpty()) return 0;
        try {
            return Integer.parseInt(digits);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private String formatStationDisplay(String name, String code) {
        if (name == null || name.isBlank()) {
            return code != null ? code : "";
        }
        if (code == null || code.isBlank() || name.equalsIgnoreCase(code)) {
            return name;
        }
        return name + " (" + code + ")";
    }

    private String textOrEmpty(JsonNode node, String field) {
        JsonNode child = node.path(field);
        if (child.isMissingNode() || child.isNull()) {
            return "";
        }
        String text = child.asText("");
        return "null".equalsIgnoreCase(text.trim()) ? "" : text.trim();
    }

    private String cleanStationName(String raw) {
        return raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }

    private record CachedEntry(Optional<TrainStatusDTO> status, Instant expiresAt) {
    }
}
