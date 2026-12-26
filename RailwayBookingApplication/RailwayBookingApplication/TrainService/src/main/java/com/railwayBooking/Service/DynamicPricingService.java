package com.railwayBooking.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.Entity.Train;
import com.railwayBooking.Messaging.TrainDemandTracker;

/**
 * Calculates Indian Railways-style dynamic fares combining:
 * 1) Segment distance pro-rating along intermediate stops (e.g. Katni -> Jabalpur on Singrauli/Dhanbad -> Jabalpur)
 * 2) Seat occupancy flexi-fare surge
 * 3) Journey date urgency
 * 4) Real-time booking velocity tracked via RabbitMQ events
 */
@Service
public class DynamicPricingService {

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private StationCatalogService stationCatalogService;

    @Autowired(required = false)
    private TrainDemandTracker demandTracker;

    public DynamicPricingService() {
    }

    public DynamicPricingService(StationCatalogService stationCatalogService, TrainDemandTracker demandTracker) {
        this.stationCatalogService = stationCatalogService;
        this.demandTracker = demandTracker;
    }

    public void enrichTrainPricing(Train train, String querySource, String queryDestination, LocalDate journeyDate) {
        if (train == null) {
            return;
        }
        StationCatalogService.RouteMatch match = stationCatalogService.matchRoute(train, querySource, queryDestination);
        List<String> stops = match != null ? match.stops() : stationCatalogService.extractOrderedStops(train);

        int totalStops = Math.max(2, stops.size());
        int totalLegs = totalStops - 1;
        int fromIdx = match != null ? match.fromIndex() : 0;
        int toIdx = match != null ? match.toIndex() : totalLegs;

        int fullDistance = (train.getDistanceKm() != null && train.getDistanceKm() > 0) ? train.getDistanceKm() : 450;
        int fullDuration = (train.getDurationMinutes() != null && train.getDurationMinutes() > 0) ? train.getDurationMinutes() : 510;
        double fullBaseFare = (train.getFare() != null && train.getFare() > 0) ? train.getFare() : 500.0;

        boolean isFullRoute = (fromIdx == 0 && toIdx == totalLegs);
        double legRatio = isFullRoute ? 1.0 : Math.max(0.15, (double) (toIdx - fromIdx) / totalLegs);

        int segDist = isFullRoute ? fullDistance : Math.max(30, (int) Math.round(fullDistance * ((double) (toIdx - fromIdx) / totalLegs)));
        int segDur = isFullRoute ? fullDuration : Math.max(30, (int) Math.round(fullDuration * ((double) (toIdx - fromIdx) / totalLegs)));

        LocalTime depBase = parseTime(train.getDepartureTime(), LocalTime.of(8, 0));
        LocalTime segDep = isFullRoute ? depBase : depBase.plusMinutes(Math.round(fullDuration * ((double) fromIdx / totalLegs)));
        LocalTime segArr = isFullRoute
                ? parseTime(train.getArrivalTime(), depBase.plusMinutes(fullDuration))
                : depBase.plusMinutes(Math.round(fullDuration * ((double) toIdx / totalLegs)));

        double segBaseFare = isFullRoute ? Math.round(fullBaseFare) : Math.max(50.0, Math.round(fullBaseFare * legRatio));

        PricingMultiplier pricing = computeDynamicMultiplier(train, journeyDate);
        double dynamicFare = Math.max(50.0, Math.round(segBaseFare * pricing.multiplier()));

        String matchedSrc = (fromIdx >= 0 && fromIdx < stops.size()) ? stops.get(fromIdx) : train.getSource();
        String matchedDst = (toIdx >= 0 && toIdx < stops.size()) ? stops.get(toIdx) : train.getDestination();

        train.setRouteStops(stops);
        train.setMatchedSource(matchedSrc);
        train.setMatchedDestination(matchedDst);
        train.setSegmentDistanceKm(segDist);
        train.setSegmentDurationMinutes(segDur);
        train.setSegmentDepartureTime(segDep.format(TIME_FMT));
        train.setSegmentArrivalTime(segArr.format(TIME_FMT));
        train.setBaseSegmentFare(segBaseFare);
        train.setDynamicFare(dynamicFare);
        train.setDynamicMultiplier(pricing.multiplier());
        train.setOccupancyPercent(pricing.occupancyPercent());
        train.setPricingTier(pricing.tier());
        train.setPricingReason(buildReason(pricing, matchedSrc, matchedDst, isFullRoute));
    }

    public DynamicFareQuoteDTO buildQuote(
            Train train,
            String boardingStation,
            String destinationStation,
            String coachClass,
            LocalDate journeyDate,
            boolean isTatkal) {
        String srcQuery = (boardingStation != null && !boardingStation.isBlank()) ? boardingStation.trim() : train.getSource();
        String dstQuery = (destinationStation != null && !destinationStation.isBlank()) ? destinationStation.trim() : train.getDestination();

        StationCatalogService.RouteMatch match = stationCatalogService.matchRoute(train, srcQuery, dstQuery);
        List<String> stops = stationCatalogService.extractOrderedStops(train);
        int totalStops = Math.max(2, stops.size());
        int totalLegs = totalStops - 1;
        int fromIdx = match != null ? match.fromIndex() : 0;
        int toIdx = match != null ? match.toIndex() : totalLegs;

        int fullDistance = (train.getDistanceKm() != null && train.getDistanceKm() > 0) ? train.getDistanceKm() : 450;
        int fullDuration = (train.getDurationMinutes() != null && train.getDurationMinutes() > 0) ? train.getDurationMinutes() : 510;
        double fullBaseFare = (train.getFare() != null && train.getFare() > 0) ? train.getFare() : 500.0;

        boolean isFullRoute = (fromIdx == 0 && toIdx == totalLegs);
        double legRatio = isFullRoute ? 1.0 : Math.max(0.15, (double) (toIdx - fromIdx) / totalLegs);

        int segDist = isFullRoute ? fullDistance : Math.max(30, (int) Math.round(fullDistance * ((double) (toIdx - fromIdx) / totalLegs)));
        int segDur = isFullRoute ? fullDuration : Math.max(30, (int) Math.round(fullDuration * ((double) (toIdx - fromIdx) / totalLegs)));

        LocalTime depBase = parseTime(train.getDepartureTime(), LocalTime.of(8, 0));
        LocalTime segDep = isFullRoute ? depBase : depBase.plusMinutes(Math.round(fullDuration * ((double) fromIdx / totalLegs)));
        LocalTime segArr = isFullRoute
                ? parseTime(train.getArrivalTime(), depBase.plusMinutes(fullDuration))
                : depBase.plusMinutes(Math.round(fullDuration * ((double) toIdx / totalLegs)));

        double segBaseFare = isFullRoute ? Math.round(fullBaseFare) : Math.max(50.0, Math.round(fullBaseFare * legRatio));

        PricingMultiplier pricing = computeDynamicMultiplier(train, journeyDate);
        double dynamicSlUnitFare = Math.max(50.0, Math.round(segBaseFare * pricing.multiplier()));

        String cls = normalizeClass(coachClass);
        double classMultiplier = classMultiplier(cls);
        double classUnitFare = Math.round(dynamicSlUnitFare * classMultiplier);
        double tatkalSurcharge = isTatkal ? calculateTatkalSurcharge(cls, classUnitFare) : 0.0;
        double gstPerSeat = "SL".equals(cls) ? 0.0 : Math.round((classUnitFare + tatkalSurcharge) * 0.05);
        double convenienceFee = "SL".equals(cls) ? 15.0 : 30.0;

        String resolvedBoard = match != null ? match.matchedBoarding() : srcQuery;
        String resolvedDest = match != null ? match.matchedDestination() : dstQuery;

        DynamicFareQuoteDTO dto = new DynamicFareQuoteDTO();
        dto.setTrainNumber(train.getTrainNumber());
        dto.setTrainName(train.getTrainName());
        dto.setBoardingStation(resolvedBoard);
        dto.setDestinationStation(resolvedDest);
        dto.setCoachClass(cls);
        dto.setJourneyDate(journeyDate != null ? journeyDate.toString() : LocalDate.now().plusDays(1).toString());
        dto.setTatkal(isTatkal);
        dto.setSegmentDistanceKm(segDist);
        dto.setFullDistanceKm(fullDistance);
        dto.setSegmentDurationMinutes(segDur);
        dto.setSegmentDepartureTime(segDep.format(TIME_FMT));
        dto.setSegmentArrivalTime(segArr.format(TIME_FMT));
        dto.setSegmentFraction(Math.round(legRatio * 100.0) / 100.0);
        dto.setFullRouteBaseFare(fullBaseFare);
        dto.setSegmentBaseFare(segBaseFare);
        dto.setDynamicMultiplier(pricing.multiplier());
        dto.setOccupancyPercent(pricing.occupancyPercent());
        dto.setRecentDemandCount(pricing.velocity());
        dto.setPricingTier(pricing.tier());
        dto.setPricingReason(buildReason(pricing, resolvedBoard, resolvedDest, isFullRoute));
        dto.setDynamicSlUnitFare(dynamicSlUnitFare);
        dto.setClassMultiplier(classMultiplier);
        dto.setClassUnitFare(classUnitFare);
        dto.setTatkalSurchargePerSeat(tatkalSurcharge);
        dto.setGstPerSeat(gstPerSeat);
        dto.setConvenienceFee(convenienceFee);
        dto.setPerSeatEstimatedTotal(classUnitFare + tatkalSurcharge + gstPerSeat + convenienceFee);
        return dto;
    }

    public PricingMultiplier computeDynamicMultiplier(Train train, LocalDate journeyDate) {
        int total = train.getTotalSeats() != null && train.getTotalSeats() > 0 ? train.getTotalSeats() : 200;
        int avail = train.getAvailableSeats() != null ? Math.max(0, Math.min(total, train.getAvailableSeats())) : total;
        double occupancyRatio = (double) (total - avail) / total;
        int occupancyPct = (int) Math.round(occupancyRatio * 100.0);

        double occupancySurge;
        String tier;
        if (occupancyRatio < 0.30) {
            occupancySurge = 0.00;
            tier = "STANDARD";
        } else if (occupancyRatio < 0.50) {
            occupancySurge = 0.10;
            tier = "MODERATE_DEMAND";
        } else if (occupancyRatio < 0.70) {
            occupancySurge = 0.20;
            tier = "HIGH_DEMAND";
        } else if (occupancyRatio < 0.85) {
            occupancySurge = 0.30;
            tier = "SURGE";
        } else if (occupancyRatio < 0.95) {
            occupancySurge = 0.40;
            tier = "PEAK_SURGE";
        } else {
            occupancySurge = 0.50;
            tier = "LAST_SEAT_SURGE";
        }

        double urgencySurge = 0.0;
        if (journeyDate != null) {
            long daysOut = ChronoUnit.DAYS.between(LocalDate.now(), journeyDate);
            if (daysOut <= 1) {
                urgencySurge = 0.10;
            } else if (daysOut <= 3) {
                urgencySurge = 0.05;
            }
        }

        int velocity = demandTracker != null ? demandTracker.getRecentBookingVelocity(train.getTrainNumber()) : 0;
        double velocitySurge = Math.min(0.15, (velocity / 3) * 0.05);

        double multiplier = Math.min(1.65, Math.round((1.0 + occupancySurge + urgencySurge + velocitySurge) * 100.0) / 100.0);
        if (multiplier > 1.0 && "STANDARD".equals(tier)) {
            tier = "DEMAND";
        }
        return new PricingMultiplier(multiplier, occupancyPct, velocity, tier);
    }

    public record PricingMultiplier(double multiplier, int occupancyPercent, int velocity, String tier) {
    }

    private String buildReason(PricingMultiplier pricing, String from, String to, boolean isFullRoute) {
        int pctBoost = (int) Math.round((pricing.multiplier() - 1.0) * 100.0);
        String demandPart = pctBoost > 0
                ? String.format("%d%% occupancy • +%d%% dynamic flexi-fare", pricing.occupancyPercent(), pctBoost)
                : String.format("%d%% occupancy • Base fare active", pricing.occupancyPercent());
        if (pricing.velocity() >= 3) {
            demandPart += " • Live demand spike";
        }
        if (!isFullRoute && from != null && to != null) {
            return demandPart + " • Segment: " + from + " \u2192 " + to;
        }
        return demandPart;
    }

    private double classMultiplier(String cls) {
        return switch (cls) {
            case "CC" -> 1.5;
            case "3A" -> 2.1;
            case "2A" -> 3.4;
            case "1A" -> 5.5;
            default -> 1.0;
        };
    }

    private String normalizeClass(String coachClass) {
        if (coachClass == null || coachClass.isBlank()) return "SL";
        return switch (coachClass.trim().toUpperCase()) {
            case "3A", "2A", "1A", "CC", "SL" -> coachClass.trim().toUpperCase();
            default -> "SL";
        };
    }

    private double calculateTatkalSurcharge(String cls, double classUnitFare) {
        return switch (cls) {
            case "SL" -> Math.min(200.0, Math.max(100.0, Math.round(classUnitFare * 0.30)));
            case "CC" -> Math.min(225.0, Math.max(125.0, Math.round(classUnitFare * 0.30)));
            case "3A" -> Math.min(400.0, Math.max(300.0, Math.round(classUnitFare * 0.30)));
            case "2A", "1A" -> Math.min(500.0, Math.max(400.0, Math.round(classUnitFare * 0.30)));
            default -> Math.min(200.0, Math.max(100.0, Math.round(classUnitFare * 0.30)));
        };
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
}
