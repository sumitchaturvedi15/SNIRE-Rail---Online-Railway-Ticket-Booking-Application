package com.railwayBooking.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.DTO.AllocationResult;
import com.railwayBooking.DTO.CoachMapDTO;
import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.TrainDTO;
import com.railwayBooking.Entity.PassengerAllocation;
import com.railwayBooking.Entity.Reservation;
import com.railwayBooking.Exception.InsufficientSeatsException;
import com.railwayBooking.Exception.ReservationNotFoundException;
import com.railwayBooking.Feign.PaymentFeignClient;
import com.railwayBooking.Feign.TrainFeignClient;
import com.railwayBooking.Messaging.BookingEventPublisher;
import com.railwayBooking.Repository.ReservationRepository;

import feign.FeignException;

@Service
public class ReservationService {

    private static final List<String> CANCELLED_STATUS = List.of("CANCELLED");
    private static final java.util.regex.Pattern PAX_NAME_PATTERN =
            java.util.regex.Pattern.compile("^[A-Za-z][A-Za-z .'-]{1,49}$");

    @Autowired
    private TrainFeignClient trainFeignClient;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private PaymentFeignClient paymentFeignClient;

    @Autowired
    private BerthAllocationService berthAllocationService;

    @Autowired
    private WaitlistService waitlistService;

    @Autowired(required = false)
    private BookingEventPublisher bookingEventPublisher;

    @Transactional
    public Reservation bookTicket(Reservation reservation) {
        if (reservation.getTrainNumber() == null || reservation.getTrainNumber().isBlank()) {
            throw new IllegalArgumentException("Train Number is required");
        }
        if (reservation.getPassengers() != null && !reservation.getPassengers().isEmpty()) {
            reservation.setSeatsBooked(reservation.getPassengers().size());
            if (reservation.getPassengerName() == null || reservation.getPassengerName().isBlank()) {
                reservation.setPassengerName(reservation.getPassengers().get(0).getPassengerName());
            }
        }
        if (reservation.getPassengerName() == null || reservation.getPassengerName().isBlank()) {
            throw new IllegalArgumentException("Passenger Name is required");
        }
        if (reservation.getSeatsBooked() == null || reservation.getSeatsBooked() <= 0) {
            throw new IllegalArgumentException("Seats booked must be at least 1");
        }
        if (reservation.getSeatsBooked() > 6) {
            throw new IllegalArgumentException("Maximum 6 passengers allowed per general booking");
        }

        String trainNumber = reservation.getTrainNumber().trim();
        reservation.setTrainNumber(trainNumber);
        reservation.setPassengerName(reservation.getPassengerName().trim());

        TrainDTO train;
        try {
            train = trainFeignClient.getTrainByNumber(trainNumber);
        } catch (FeignException.NotFound e) {
            throw new ReservationNotFoundException("Train not found with number: " + trainNumber);
        } catch (FeignException e) {
            throw new IllegalStateException("Unable to reach TrainService: " + e.getMessage());
        }

        if (train == null) {
            throw new ReservationNotFoundException("Train not found with number: " + trainNumber);
        }

        String coachClass = berthAllocationService.normalizeClass(reservation.getCoachClass());
        LocalDate journeyDate = reservation.getJourneyDate() != null
                ? reservation.getJourneyDate()
                : LocalDate.now().plusDays(1);
        String boarding = (reservation.getBoardingStation() != null && !reservation.getBoardingStation().isBlank())
                ? reservation.getBoardingStation().trim()
                : (train.getSource() != null ? train.getSource() : "Origin");
        String destination = (reservation.getDestinationStation() != null && !reservation.getDestinationStation().isBlank())
                ? reservation.getDestinationStation().trim()
                : (train.getDestination() != null ? train.getDestination() : "Destination");
        if (boarding.equalsIgnoreCase(destination)) {
            throw new IllegalArgumentException("Boarding and destination stations cannot be the same");
        }

        reservation.setCoachClass(coachClass);
        reservation.setJourneyDate(journeyDate);
        reservation.setBoardingStation(boarding);
        reservation.setDestinationStation(destination);
        reservation.setCreatedAt(LocalDateTime.now());
        if (reservation.getBookedBy() == null || reservation.getBookedBy().isBlank()) {
            reservation.setBookedBy(resolveAuthenticatedUsername(reservation.getPassengerName()));
        }

        List<PassengerAllocation> passengerList = normalizePassengers(reservation);

        int availableSeats = train.getAvailableSeats() != null ? train.getAvailableSeats() : 0;
        int requestedSeats = reservation.getSeatsBooked();
        boolean seatDecreasedInTrainService = false;

        if (availableSeats >= requestedSeats) {
            // Confirmed berth allocation
            List<Reservation> existing = reservationRepository
                    .findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                            trainNumber, journeyDate, coachClass, CANCELLED_STATUS);
            Set<String> occupied = berthAllocationService.collectOccupiedBerths(existing);

            List<BerthAllocationService.PassengerSpec> specs = new ArrayList<>();
            for (PassengerAllocation pa : passengerList) {
                specs.add(new BerthAllocationService.PassengerSpec(
                        pa.getPassengerName(), pa.getAge(), pa.getGender(), pa.getBerthPreference()));
            }
            List<AllocationResult> allocated = berthAllocationService.allocateGroup(coachClass, specs, occupied);
            if (allocated.size() == requestedSeats) {
                try {
                    trainFeignClient.decreaseSeat(trainNumber, requestedSeats);
                    seatDecreasedInTrainService = true;
                } catch (FeignException e) {
                    throw new InsufficientSeatsException("Could not reserve seats on train " + trainNumber + ": " + e.getMessage());
                }

                applyConfirmedBerths(reservation, passengerList, allocated);
                reservation.setBookingType(reservation.isTatkal() ? "TATKAL" : "GENERAL");
                reservation.setWaitlistNumber(null);
                reservation.setConfirmationProbability(100);
            } else {
                assignRacOrWaitlist(reservation, passengerList, trainNumber, journeyDate, coachClass);
            }
        } else if (availableSeats > 0) {
            throw new InsufficientSeatsException("Only " + availableSeats + " confirmed seat(s) remain on train "
                    + trainNumber + ". Please reduce passengers to " + availableSeats + ".");
        } else {
            // Confirmed seats exhausted -> RAC or Waitlist queue
            assignRacOrWaitlist(reservation, passengerList, trainNumber, journeyDate, coachClass);
        }

        // Compute dynamic + segment fare breakdown
        applyFareBreakdown(reservation, train, coachClass, requestedSeats);

        Reservation savedReservation;
        try {
            String pnr = "PNR" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(10, 99);
            reservation.setPnrNumber(pnr);
            reservation.setStatus("PENDING_PAYMENT");
            savedReservation = reservationRepository.save(reservation);
        } catch (Exception saveEx) {
            if (seatDecreasedInTrainService) {
                try {
                    trainFeignClient.increaseSeat(trainNumber, requestedSeats);
                } catch (Exception compEx) {
                    System.err.println("Warning: Seat rollback failed after save error: " + compEx.getMessage());
                }
            }
            throw saveEx;
        }

        if (bookingEventPublisher != null) {
            bookingEventPublisher.publishBookingCreated(savedReservation);
        }

        PaymentRequest paymentRequest = new PaymentRequest();
        paymentRequest.setReservationId(savedReservation.getReservationId());
        paymentRequest.setAmount(savedReservation.getTotalFare());
        paymentRequest.setBookingCategory("REGULAR");

        try {
            String paymentResponse = paymentFeignClient.createOrder(paymentRequest);
            System.out.println("Payment order response: " + paymentResponse);
        } catch (Exception e) {
            System.err.println("Warning: Payment order creation failed: " + e.getMessage());
        }

        return savedReservation;
    }

    public List<Reservation> getAllReservations() {
        return reservationRepository.findAll();
    }

    public List<Reservation> getMyReservations(String username) {
        if (username == null || username.isBlank()) {
            return List.of();
        }
        String clean = username.trim();
        return reservationRepository.findByBookedByIgnoreCaseOrPassengerNameIgnoreCaseOrderByReservationIdDesc(clean, clean);
    }

    public Reservation getReservationById(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ReservationNotFoundException("Reservation Not Found with id: " + id));
    }

    public Reservation getReservationByPnr(String pnr) {
        return reservationRepository.findByPnrNumber(pnr != null ? pnr.trim() : "")
                .orElseThrow(() -> new ReservationNotFoundException("PNR Not Found: " + pnr));
    }

    public List<String> getOccupiedBerths(String trainNumber, LocalDate journeyDate, String coachClass) {
        String cls = berthAllocationService.normalizeClass(coachClass);
        List<Reservation> active = reservationRepository
                .findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                        trainNumber.trim(), journeyDate, cls, CANCELLED_STATUS);
        return new ArrayList<>(berthAllocationService.collectOccupiedBerths(active));
    }

    public CoachMapDTO getCoachMap(String trainNumber, LocalDate journeyDate, String coachClass) {
        String cls = berthAllocationService.normalizeClass(coachClass);
        List<Reservation> active = reservationRepository
                .findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                        trainNumber.trim(), journeyDate, cls, CANCELLED_STATUS);
        return berthAllocationService.buildCoachMap(trainNumber.trim(), journeyDate, cls, active);
    }

    public Map<String, Object> getQueueStats(String trainNumber, LocalDate journeyDate) {
        long racCount = reservationRepository.countByTrainNumberAndJourneyDateAndStatus(trainNumber.trim(), journeyDate, "RAC");
        long wlCount = reservationRepository.countByTrainNumberAndJourneyDateAndStatus(trainNumber.trim(), journeyDate, "WAITLIST");
        return Map.of(
                "trainNumber", trainNumber.trim(),
                "journeyDate", journeyDate.toString(),
                "racCount", racCount,
                "waitlistCount", wlCount);
    }

    @Transactional
    public String cancelReservation(Long id) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ReservationNotFoundException("Reservation Not Found with id: " + id));

        enforceOwnershipIfUser(reservation);

        if ("CANCELLED".equalsIgnoreCase(reservation.getStatus())) {
            return "Reservation Already Cancelled";
        }

        String priorBookingType = reservation.getBookingType();
        boolean heldPhysicalBerth = "GENERAL".equalsIgnoreCase(priorBookingType)
                || "TATKAL".equalsIgnoreCase(priorBookingType);
        int seatsToRestore = (reservation.getSeatsBooked() != null && reservation.getSeatsBooked() > 0)
                ? reservation.getSeatsBooked() : 1;

        reservation.setStatus("CANCELLED");
        if (reservation.getPassengers() != null) {
            for (PassengerAllocation pa : reservation.getPassengers()) {
                pa.setPassengerStatus("CANCELLED");
            }
        }
        reservationRepository.save(reservation);

        if (heldPhysicalBerth) {
            int remaining = waitlistService.processUpgradeReturningRemaining(
                    reservation.getTrainNumber(),
                    reservation.getJourneyDate(),
                    reservation.getCoachClass(),
                    seatsToRestore);
            if (remaining > 0) {
                try {
                    trainFeignClient.increaseSeat(reservation.getTrainNumber(), remaining);
                } catch (Exception e) {
                    System.err.println("Warning: Could not restore seats in TrainService: " + e.getMessage());
                }
            }
        } else if ("RAC".equalsIgnoreCase(priorBookingType) || "WAITLIST".equalsIgnoreCase(priorBookingType)) {
            waitlistService.renumberQueue(
                    reservation.getTrainNumber(),
                    reservation.getJourneyDate(),
                    reservation.getCoachClass(),
                    priorBookingType.toUpperCase());
        }

        if (bookingEventPublisher != null) {
            bookingEventPublisher.publishBookingCancelled(reservation);
        }

        return "Reservation Cancelled Successfully";
    }

    public TrainDTO testTrain(String trainNumber) {
        return trainFeignClient.getTrainByNumber(trainNumber);
    }

    @Transactional
    public String confirmReservation(Long reservationId) {
        Reservation reservation = reservationRepository.findWithLockByReservationId(reservationId)
                .or(() -> reservationRepository.findById(reservationId))
                .orElseThrow(() -> new ReservationNotFoundException("Reservation Not Found with id: " + reservationId));

        if ("CANCELLED".equalsIgnoreCase(reservation.getStatus())) {
            throw new IllegalArgumentException("Cannot confirm a cancelled reservation");
        }

        if (!"PENDING_PAYMENT".equalsIgnoreCase(reservation.getStatus())) {
            return "Already Confirmed (" + reservation.getStatus() + ")";
        }

        if ("RAC".equalsIgnoreCase(reservation.getBookingType())) {
            reservation.setStatus("RAC");
        } else if ("WAITLIST".equalsIgnoreCase(reservation.getBookingType())) {
            reservation.setStatus("WAITLIST");
        } else {
            reservation.setStatus("CONFIRMED");
            reservation.setConfirmationProbability(100);
        }
        Reservation saved = reservationRepository.save(reservation);
        if (bookingEventPublisher != null) {
            bookingEventPublisher.publishBookingConfirmed(saved);
        }

        return "Reservation Confirmed Successfully";
    }

    @Transactional
    public String confirmReservationIdempotent(Long reservationId) {
        Reservation reservation = reservationRepository.findWithLockByReservationId(reservationId)
                .or(() -> reservationRepository.findById(reservationId))
                .orElse(null);
        if (reservation == null || "CANCELLED".equalsIgnoreCase(reservation.getStatus())) {
            return "Ignored";
        }
        if ("PENDING_PAYMENT".equalsIgnoreCase(reservation.getStatus())) {
            return confirmReservation(reservationId);
        }
        return "Already Confirmed (" + reservation.getStatus() + ")";
    }

    public double calculateTatkalSurcharge(String coachClass, double baseFarePerSeat) {
        String cls = berthAllocationService.normalizeClass(coachClass);
        return switch (cls) {
            case "SL" -> Math.min(200.0, Math.max(100.0, Math.round(baseFarePerSeat * 0.30)));
            case "CC" -> Math.min(225.0, Math.max(125.0, Math.round(baseFarePerSeat * 0.30)));
            case "3A" -> Math.min(400.0, Math.max(300.0, Math.round(baseFarePerSeat * 0.30)));
            case "2A", "1A" -> Math.min(500.0, Math.max(400.0, Math.round(baseFarePerSeat * 0.30)));
            default -> Math.min(200.0, Math.max(100.0, Math.round(baseFarePerSeat * 0.30)));
        };
    }

    private List<PassengerAllocation> normalizePassengers(Reservation reservation) {
        List<PassengerAllocation> list = reservation.getPassengers();
        if (list != null && !list.isEmpty()) {
            for (PassengerAllocation pa : list) {
                pa.setId(null);
                pa.setReservation(reservation);
                String rawName = (pa.getPassengerName() == null || pa.getPassengerName().isBlank())
                        ? reservation.getPassengerName()
                        : pa.getPassengerName();
                String cleanName = validatePassengerName(rawName);
                pa.setPassengerName(cleanName);
                int age = pa.getAge() != null
                        ? pa.getAge()
                        : (reservation.getPassengerAge() != null ? reservation.getPassengerAge() : 28);
                if (age < 1 || age > 120) {
                    throw new IllegalArgumentException("Passenger age must be between 1 and 120");
                }
                pa.setAge(age);
                String rawGender = (pa.getGender() == null || pa.getGender().isBlank())
                        ? reservation.getPassengerGender()
                        : pa.getGender();
                pa.setGender(normalizePassengerGender(rawGender));
                if (pa.getBerthPreference() == null || pa.getBerthPreference().isBlank()) {
                    pa.setBerthPreference(reservation.getBerthPreference() != null ? reservation.getBerthPreference() : "LOWER");
                }
            }
            reservation.setPassengerName(list.get(0).getPassengerName());
            return list;
        }

        String leadName = validatePassengerName(reservation.getPassengerName());
        reservation.setPassengerName(leadName);
        int leadAge = reservation.getPassengerAge() != null ? reservation.getPassengerAge() : 28;
        if (leadAge < 1 || leadAge > 120) {
            throw new IllegalArgumentException("Passenger age must be between 1 and 120");
        }
        String leadGender = normalizePassengerGender(reservation.getPassengerGender());

        List<PassengerAllocation> generated = new ArrayList<>();
        int count = reservation.getSeatsBooked();
        for (int i = 0; i < count; i++) {
            PassengerAllocation pa = new PassengerAllocation();
            pa.setReservation(reservation);
            pa.setPassengerName(count == 1 ? leadName : leadName + " Guest " + (i + 1));
            pa.setAge(leadAge);
            pa.setGender(leadGender);
            pa.setBerthPreference(reservation.getBerthPreference() != null ? reservation.getBerthPreference() : "LOWER");
            generated.add(pa);
        }
        reservation.setPassengers(generated);
        return generated;
    }

    private String validatePassengerName(String raw) {
        String clean = raw != null ? raw.trim().replaceAll("\\s+", " ") : "";
        if (!PAX_NAME_PATTERN.matcher(clean).matches()) {
            throw new IllegalArgumentException(
                    "Passenger name must be 2-50 characters and contain only letters, spaces, dots, hyphens, or apostrophes");
        }
        return clean;
    }

    private String normalizePassengerGender(String raw) {
        if (raw == null || raw.isBlank()) {
            return "M";
        }
        String g = raw.trim().toUpperCase();
        if (g.startsWith("F")) return "F";
        if (g.startsWith("O")) return "O";
        return "M";
    }

    private void applyConfirmedBerths(
            Reservation reservation,
            List<PassengerAllocation> passengerList,
            List<AllocationResult> allocated) {
        StringBuilder berthNumbers = new StringBuilder();
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < allocated.size(); i++) {
            AllocationResult ar = allocated.get(i);
            PassengerAllocation pa = passengerList.get(i);
            pa.setCoachNumber(ar.getCoachNumber());
            pa.setBerthNumber(ar.getBerthNumber());
            pa.setBerthType(ar.getBerthType());
            pa.setPassengerStatus("CONFIRMED");
            pa.setWaitlistPosition(null);

            if (i > 0) {
                berthNumbers.append(", ");
                summary.append(", ");
            }
            berthNumbers.append(ar.getBerthNumber());
            summary.append(ar.getCoachNumber()).append("-").append(ar.getBerthNumber())
                    .append(" (").append(ar.getBerthType()).append(")");
        }
        reservation.setCoachNumber(allocated.get(0).getCoachNumber());
        reservation.setBerthNumber(berthNumbers.toString());
        reservation.setBerthType(allocated.get(0).getBerthType());
        reservation.setAllocatedBerthsSummary(summary.toString());
    }

    private void assignRacOrWaitlist(
            Reservation reservation,
            List<PassengerAllocation> passengerList,
            String trainNumber,
            LocalDate journeyDate,
            String coachClass) {
        int nextRac = waitlistService.getNextRacNumber(trainNumber, journeyDate, coachClass);
        if (nextRac <= WaitlistService.MAX_RAC_PER_CLASS && !"CC".equals(coachClass) && !"1A".equals(coachClass)) {
            reservation.setBookingType("RAC");
            reservation.setWaitlistNumber(nextRac);
            reservation.setCoachNumber(berthAllocationService.getCoachPrefix(coachClass) + "1");
            reservation.setBerthNumber("RAC-" + nextRac);
            reservation.setBerthType("RAC_SIDE_LOWER");
            reservation.setAllocatedBerthsSummary("RAC-" + nextRac + " (Side Lower Shared)");
            reservation.setConfirmationProbability(waitlistService.calculateConfirmationProbability("RAC", nextRac));
            for (PassengerAllocation pa : passengerList) {
                pa.setCoachNumber(reservation.getCoachNumber());
                pa.setBerthNumber("RAC-" + nextRac);
                pa.setBerthType("RAC_SIDE_LOWER");
                pa.setPassengerStatus("RAC");
                pa.setWaitlistPosition(nextRac);
            }
            return;
        }

        int nextWl = waitlistService.getNextWaitlistNumber(trainNumber, journeyDate, coachClass);
        if (nextWl <= WaitlistService.MAX_WL_PER_CLASS) {
            reservation.setBookingType("WAITLIST");
            reservation.setWaitlistNumber(nextWl);
            reservation.setCoachNumber("--");
            reservation.setBerthNumber("WL-" + nextWl);
            reservation.setBerthType("WAITLIST");
            reservation.setAllocatedBerthsSummary("GNWL #" + nextWl);
            reservation.setConfirmationProbability(waitlistService.calculateConfirmationProbability("WAITLIST", nextWl));
            for (PassengerAllocation pa : passengerList) {
                pa.setCoachNumber("--");
                pa.setBerthNumber("WL-" + nextWl);
                pa.setBerthType("WAITLIST");
                pa.setPassengerStatus("WAITLIST");
                pa.setWaitlistPosition(nextWl);
            }
            return;
        }

        throw new InsufficientSeatsException(
                "All Confirmed, RAC, and Waitlist quotas are currently full for train " + trainNumber + " (" + coachClass + ")");
    }

    private void applyFareBreakdown(Reservation reservation, TrainDTO train, String coachClass, int seatsBooked) {
        DynamicFareQuoteDTO quote = null;
        try {
            quote = trainFeignClient.getFareQuote(
                    train.getTrainNumber(),
                    reservation.getBoardingStation(),
                    reservation.getDestinationStation(),
                    coachClass,
                    reservation.getJourneyDate(),
                    reservation.isTatkal());
        } catch (Exception ignored) {
        }

        if (quote != null && quote.getClassUnitFare() > 0) {
            if (quote.getBoardingStation() != null && !quote.getBoardingStation().isBlank()) {
                reservation.setBoardingStation(quote.getBoardingStation());
            }
            if (quote.getDestinationStation() != null && !quote.getDestinationStation().isBlank()) {
                reservation.setDestinationStation(quote.getDestinationStation());
            }
            double baseFare = Math.round(quote.getClassUnitFare() * seatsBooked);
            double gst = "SL".equals(coachClass) ? 0.0 : Math.round(baseFare * 0.05);
            double convenienceFee = "SL".equals(coachClass) ? 15.0 : 30.0;
            double total = baseFare + gst + convenienceFee;

            reservation.setBaseFare(baseFare);
            reservation.setGstAmount(gst);
            reservation.setConvenienceFee(convenienceFee);
            reservation.setTotalFare(total);
            reservation.setDynamicMultiplier(quote.getDynamicMultiplier());
            reservation.setPricingTier(quote.getPricingTier());
            reservation.setPricingNote(quote.getPricingReason());
            return;
        }

        double unitFare = train.getFare() != null ? train.getFare() : 500.0;
        double multiplier = switch (coachClass) {
            case "CC" -> 1.5;
            case "3A" -> 2.1;
            case "2A" -> 3.4;
            case "1A" -> 5.5;
            default -> 1.0;
        };
        double baseFare = Math.round(unitFare * multiplier * seatsBooked);
        double gst = "SL".equals(coachClass) ? 0.0 : Math.round(baseFare * 0.05);
        double convenienceFee = "SL".equals(coachClass) ? 15.0 : 30.0;
        double total = baseFare + gst + convenienceFee;

        reservation.setBaseFare(baseFare);
        reservation.setGstAmount(gst);
        reservation.setConvenienceFee(convenienceFee);
        reservation.setTotalFare(total);
        reservation.setDynamicMultiplier(1.0);
        reservation.setPricingTier("STANDARD");
    }

    private void enforceOwnershipIfUser(Reservation reservation) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null
                || "anonymousUser".equalsIgnoreCase(auth.getName())) {
            return;
        }
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equalsIgnoreCase(a.getAuthority()) || "ADMIN".equalsIgnoreCase(a.getAuthority()));
        if (isAdmin) {
            return;
        }
        String owner = reservation.getBookedBy();
        if (owner != null && !owner.isBlank() && !owner.equalsIgnoreCase(auth.getName())) {
            throw new org.springframework.security.access.AccessDeniedException("You can only modify your own reservations");
        }
    }

    private String resolveAuthenticatedUsername(String fallback) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().isBlank()
                && !"anonymousUser".equalsIgnoreCase(auth.getName())) {
            return auth.getName();
        }
        return fallback;
    }
}
