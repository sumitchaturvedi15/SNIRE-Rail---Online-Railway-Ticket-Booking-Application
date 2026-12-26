package com.railwayBooking.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.TatkalBookingRequest;
import com.railwayBooking.DTO.TatkalWindowStatusDTO;
import com.railwayBooking.DTO.TrainDTO;
import com.railwayBooking.Entity.TatkalPassengerAllocation;
import com.railwayBooking.Entity.TatkalReservation;
import com.railwayBooking.Exception.TatkalBookingException;
import com.railwayBooking.Exception.TatkalNotFoundException;
import com.railwayBooking.Feign.PaymentFeignClient;
import com.railwayBooking.Feign.TrainFeignClient;
import com.railwayBooking.Messaging.TatkalEventPublisher;
import com.railwayBooking.Repository.TatkalRepository;

import feign.FeignException;

@Service
public class TatkalService {

    private static final int MAX_TATKAL_PASSENGERS = 4;
    private static final int MAX_TQWL = 10;
    private static final List<String> CANCELLED_STATUS = List.of("CANCELLED");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final java.util.regex.Pattern PAX_NAME_PATTERN =
            java.util.regex.Pattern.compile("^[A-Za-z][A-Za-z .'-]{1,49}$");

    @Autowired
    private TatkalRepository tatkalRepository;

    @Autowired
    private TrainFeignClient trainFeignClient;

    @Autowired
    private PaymentFeignClient paymentFeignClient;

    @Autowired(required = false)
    private TatkalEventPublisher tatkalEventPublisher;

    @Value("${snire.tatkal.allow-demo-bypass:true}")
    private boolean allowDemoBypass = true;

    private Clock clock = Clock.systemDefaultZone();

    public void setClock(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public TatkalWindowStatusDTO getWindowStatus(String trainNumber, LocalDate journeyDate, String coachClass) {
        TrainDTO train = fetchTrain(trainNumber);
        String cls = normalizeClass(coachClass);
        return evaluateWindow(train, journeyDate, cls);
    }

    @Transactional
    public TatkalReservation bookTatkal(TatkalBookingRequest req) {
        if (req == null || req.getTrainNumber() == null || req.getTrainNumber().isBlank()) {
            throw new IllegalArgumentException("Train number is required");
        }
        if (req.getJourneyDate() == null) {
            throw new IllegalArgumentException("Journey date is required");
        }

        List<TatkalBookingRequest.PassengerInput> inputs = resolvePassengerInputs(req);
        if (inputs.isEmpty()) {
            throw new IllegalArgumentException("At least one passenger is required");
        }
        if (inputs.size() > MAX_TATKAL_PASSENGERS) {
            throw new TatkalBookingException("IRCTC Tatkal allows maximum " + MAX_TATKAL_PASSENGERS + " passengers per PNR");
        }

        String trainNumber = req.getTrainNumber().trim();
        String cls = normalizeClass(req.getCoachClass());
        TrainDTO train = fetchTrain(trainNumber);

        TatkalWindowStatusDTO window = evaluateWindow(train, req.getJourneyDate(), cls);
        boolean bypass = allowDemoBypass && req.isDemoBypassWindow();
        if (!window.isOpen() && !bypass) {
            throw new TatkalBookingException(window.getMessage());
        }

        TatkalReservation entity = new TatkalReservation();
        entity.setTrainNumber(trainNumber);
        entity.setPassengerName(inputs.get(0).getPassengerName().trim());
        entity.setPassengerAge(inputs.get(0).getAge());
        entity.setPassengerGender(inputs.get(0).getGender());
        entity.setSeatsBooked(inputs.size());
        entity.setCoachClass(cls);
        entity.setBerthPreference(inputs.get(0).getBerthPreference());
        entity.setBoardingStation(req.getBoardingStation() != null && !req.getBoardingStation().isBlank()
                ? req.getBoardingStation().trim()
                : train.getSource());
        entity.setDestinationStation(req.getDestinationStation() != null && !req.getDestinationStation().isBlank()
                ? req.getDestinationStation().trim()
                : train.getDestination());
        if (entity.getBoardingStation() != null && entity.getDestinationStation() != null
                && entity.getBoardingStation().equalsIgnoreCase(entity.getDestinationStation())) {
            throw new IllegalArgumentException("Boarding and destination stations cannot be the same");
        }
        entity.setJourneyDate(req.getJourneyDate());
        entity.setBookingTime(LocalDateTime.now(clock));
        entity.setBookedBy(resolveAuthenticatedUsername(entity.getPassengerName()));

        int tatkalAvailable = train.getTatkalAvailable() != null ? train.getTatkalAvailable() : 0;
        boolean tatkalDecreased = false;

        List<TatkalPassengerAllocation> paxEntities = new ArrayList<>();
        if (tatkalAvailable >= inputs.size()) {
            try {
                trainFeignClient.decreaseTatkalSeat(trainNumber, inputs.size());
                tatkalDecreased = true;
            } catch (FeignException e) {
                throw new TatkalBookingException("Unable to reserve Tatkal quota: " + e.getMessage());
            }

            List<TatkalReservation> existing = tatkalRepository
                    .findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                            trainNumber, req.getJourneyDate(), cls, CANCELLED_STATUS);
            Set<String> occupied = collectOccupiedBerths(existing);
            allocateTatkalBerths(entity, paxEntities, inputs, cls, occupied);
            entity.setBookingType("TATKAL");
            entity.setWaitlistNumber(null);
            entity.setConfirmationProbability(100);
        } else if (tatkalAvailable > 0) {
            throw new TatkalBookingException("Only " + tatkalAvailable + " Tatkal quota seat(s) left. Reduce passengers or try General booking.");
        } else {
            long currentTqwl = tatkalRepository
                    .countByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotIn(
                            trainNumber, req.getJourneyDate(), cls, "TATKAL_WAITLIST", CANCELLED_STATUS);
            int nextWl = (int) currentTqwl + 1;
            if (nextWl > MAX_TQWL) {
                throw new TatkalBookingException("Tatkal quota and TQWL queue are completely full for train " + trainNumber);
            }
            entity.setBookingType("TATKAL_WAITLIST");
            entity.setWaitlistNumber(nextWl);
            entity.setCoachNumber("--");
            entity.setBerthNumber("TQWL-" + nextWl);
            entity.setBerthType("WAITLIST");
            entity.setAllocatedBerthsSummary("TQWL #" + nextWl);
            entity.setConfirmationProbability(Math.max(15, 70 - (nextWl - 1) * 6));
            for (TatkalBookingRequest.PassengerInput in : inputs) {
                TatkalPassengerAllocation pa = buildPassengerAllocation(entity, in);
                pa.setCoachNumber("--");
                pa.setBerthNumber("TQWL-" + nextWl);
                pa.setBerthType("WAITLIST");
                pa.setPassengerStatus("WAITLIST");
                pa.setWaitlistPosition(nextWl);
                paxEntities.add(pa);
            }
        }

        entity.setPassengers(paxEntities);
        applyTatkalFareBreakdown(entity, train, cls, inputs.size());

        TatkalReservation saved;
        try {
            entity.setPnrNumber("TKL" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(10, 99));
            entity.setStatus("PENDING_PAYMENT");
            saved = tatkalRepository.save(entity);
        } catch (Exception ex) {
            if (tatkalDecreased) {
                try {
                    trainFeignClient.increaseTatkalSeat(trainNumber, inputs.size());
                } catch (Exception comp) {
                    System.err.println("Warning: Tatkal quota rollback failed: " + comp.getMessage());
                }
            }
            throw ex;
        }

        if (tatkalEventPublisher != null) {
            tatkalEventPublisher.publishTatkalCreated(saved);
        }

        PaymentRequest paymentRequest = new PaymentRequest();
        paymentRequest.setReservationId(saved.getTatkalId());
        paymentRequest.setAmount(saved.getTotalFare());
        paymentRequest.setBookingCategory("TATKAL");

        try {
            paymentFeignClient.createOrder(paymentRequest);
        } catch (Exception e) {
            System.err.println("Warning: Tatkal payment order creation failed: " + e.getMessage());
        }

        return saved;
    }

    public List<TatkalReservation> getAllTatkal() {
        return tatkalRepository.findAll();
    }

    public List<TatkalReservation> getMyTatkal(String username) {
        if (username == null || username.isBlank()) {
            return List.of();
        }
        String clean = username.trim();
        return tatkalRepository.findByBookedByIgnoreCaseOrPassengerNameIgnoreCaseOrderByTatkalIdDesc(clean, clean);
    }

    public TatkalReservation getById(Long id) {
        return tatkalRepository.findById(id)
                .orElseThrow(() -> new TatkalNotFoundException("Tatkal booking not found with id: " + id));
    }

    public TatkalReservation getByPnr(String pnr) {
        return tatkalRepository.findByPnrNumber(pnr != null ? pnr.trim() : "")
                .orElseThrow(() -> new TatkalNotFoundException("Tatkal PNR not found: " + pnr));
    }

    public List<TatkalReservation> getForTrainDate(String trainNumber, LocalDate date) {
        if (trainNumber == null || trainNumber.isBlank() || date == null) {
            throw new IllegalArgumentException("Train number and journey date are required");
        }
        return tatkalRepository.findByTrainNumberAndJourneyDate(trainNumber.trim(), date);
    }

    @Transactional
    public String confirmTatkal(Long id) {
        TatkalReservation entity = tatkalRepository.findWithLockByTatkalId(id)
                .or(() -> tatkalRepository.findById(id))
                .orElseThrow(() -> new TatkalNotFoundException("Tatkal booking not found with id: " + id));
        if ("CANCELLED".equalsIgnoreCase(entity.getStatus())) {
            throw new IllegalArgumentException("Cannot confirm a cancelled Tatkal booking");
        }
        if (!"PENDING_PAYMENT".equalsIgnoreCase(entity.getStatus())) {
            return "Already Confirmed (" + entity.getStatus() + ")";
        }
        if ("TATKAL_WAITLIST".equalsIgnoreCase(entity.getBookingType())) {
            entity.setStatus("WAITLIST");
        } else {
            entity.setStatus("CONFIRMED");
            entity.setConfirmationProbability(100);
        }
        TatkalReservation saved = tatkalRepository.save(entity);
        if (tatkalEventPublisher != null) {
            tatkalEventPublisher.publishTatkalConfirmed(saved);
        }
        return "Tatkal Reservation Confirmed Successfully";
    }

    @Transactional
    public String confirmTatkalIdempotent(Long id) {
        TatkalReservation entity = tatkalRepository.findWithLockByTatkalId(id)
                .or(() -> tatkalRepository.findById(id))
                .orElse(null);
        if (entity == null || "CANCELLED".equalsIgnoreCase(entity.getStatus())) {
            return "Ignored";
        }
        if ("PENDING_PAYMENT".equalsIgnoreCase(entity.getStatus())) {
            return confirmTatkal(id);
        }
        return "Already Confirmed (" + entity.getStatus() + ")";
    }

    @Transactional
    public String cancelTatkal(Long id) {
        TatkalReservation entity = getById(id);
        if ("CANCELLED".equalsIgnoreCase(entity.getStatus())) {
            return "Tatkal Reservation Already Cancelled";
        }

        String priorType = entity.getBookingType();
        int seats = entity.getSeatsBooked() != null && entity.getSeatsBooked() > 0 ? entity.getSeatsBooked() : 1;

        entity.setStatus("CANCELLED");
        if (entity.getPassengers() != null) {
            for (TatkalPassengerAllocation pa : entity.getPassengers()) {
                pa.setPassengerStatus("CANCELLED");
            }
        }
        tatkalRepository.save(entity);

        if ("TATKAL".equalsIgnoreCase(priorType)) {
            int remaining = upgradeWaitlistedTatkal(
                    entity.getTrainNumber(), entity.getJourneyDate(), entity.getCoachClass(), seats);
            if (remaining > 0) {
                try {
                    trainFeignClient.increaseTatkalSeat(entity.getTrainNumber(), remaining);
                } catch (Exception e) {
                    System.err.println("Warning: Could not restore Tatkal seats in TrainService: " + e.getMessage());
                }
            }
        } else if ("TATKAL_WAITLIST".equalsIgnoreCase(priorType)) {
            renumberTqwl(entity.getTrainNumber(), entity.getJourneyDate(), entity.getCoachClass());
        }

        if (tatkalEventPublisher != null) {
            tatkalEventPublisher.publishTatkalCancelled(entity);
        }

        return "Tatkal Reservation Cancelled Successfully";
    }

    public double calculateTatkalSurchargePerSeat(String coachClass, double baseUnitFare) {
        String cls = normalizeClass(coachClass);
        return switch (cls) {
            case "SL" -> Math.min(200.0, Math.max(100.0, Math.round(baseUnitFare * 0.30)));
            case "CC" -> Math.min(225.0, Math.max(125.0, Math.round(baseUnitFare * 0.30)));
            case "3A" -> Math.min(400.0, Math.max(300.0, Math.round(baseUnitFare * 0.30)));
            case "2A", "1A" -> Math.min(500.0, Math.max(400.0, Math.round(baseUnitFare * 0.30)));
            default -> Math.min(200.0, Math.max(100.0, Math.round(baseUnitFare * 0.30)));
        };
    }

    private TatkalWindowStatusDTO evaluateWindow(TrainDTO train, LocalDate journeyDate, String cls) {
        LocalDateTime now = LocalDateTime.now(clock);
        boolean isAc = !"SL".equals(cls);
        LocalTime openTime = isAc ? LocalTime.of(10, 0) : LocalTime.of(11, 0);
        LocalDateTime opensAt = LocalDateTime.of(journeyDate.minusDays(1), openTime);

        LocalTime depTime = parseTime(train.getDepartureTime(), LocalTime.of(8, 0));
        LocalDateTime departureDt = LocalDateTime.of(journeyDate, depTime);
        LocalDateTime closesAt = departureDt.minusHours(4);

        TatkalWindowStatusDTO dto = new TatkalWindowStatusDTO();
        dto.setCoachClass(cls);
        dto.setOpensAt(opensAt.format(DT_FMT));
        dto.setClosesAt(closesAt.format(DT_FMT));
        dto.setServerTime(now.format(DT_FMT));
        dto.setTatkalAvailable(train.getTatkalAvailable() != null ? train.getTatkalAvailable() : 0);
        dto.setTatkalQuota(train.getTatkalQuota() != null ? train.getTatkalQuota() : 0);

        if (now.isBefore(opensAt)) {
            dto.setOpen(false);
            dto.setStatusLabel("NOT_YET_OPEN");
            dto.setMessage(String.format("Tatkal booking for %s opens at %s (%s quota: 10:00 AM AC / 11:00 AM SL, 1 day prior).",
                    cls, opensAt.format(DT_FMT), isAc ? "AC" : "Non-AC"));
        } else if (now.isAfter(closesAt)) {
            dto.setOpen(false);
            dto.setStatusLabel("CLOSED");
            dto.setMessage("Tatkal booking window closed at " + closesAt.format(DT_FMT) + " (4 hours before train departure).");
        } else {
            dto.setOpen(true);
            dto.setStatusLabel("OPEN");
            dto.setMessage("Tatkal booking window is OPEN until " + closesAt.format(DT_FMT));
        }
        return dto;
    }

    private TrainDTO fetchTrain(String trainNumber) {
        try {
            TrainDTO train = trainFeignClient.getTrainByNumber(trainNumber.trim());
            if (train == null) {
                throw new TatkalNotFoundException("Train not found with number: " + trainNumber);
            }
            return train;
        } catch (FeignException.NotFound e) {
            throw new TatkalNotFoundException("Train not found with number: " + trainNumber);
        } catch (FeignException e) {
            throw new IllegalStateException("Unable to reach TrainService: " + e.getMessage());
        }
    }

    private List<TatkalBookingRequest.PassengerInput> resolvePassengerInputs(TatkalBookingRequest req) {
        String cls = normalizeClass(req.getCoachClass());
        String defaultPref = "CC".equals(cls) ? "WINDOW" : "LOWER";
        if (req.getPassengers() != null && !req.getPassengers().isEmpty()) {
            List<TatkalBookingRequest.PassengerInput> clean = new ArrayList<>();
            for (TatkalBookingRequest.PassengerInput p : req.getPassengers()) {
                String cleanName = validatePassengerName(p.getPassengerName());
                p.setPassengerName(cleanName);
                int age = p.getAge() != null ? p.getAge() : 28;
                if (age < 1 || age > 120) {
                    throw new IllegalArgumentException("Passenger age must be between 1 and 120");
                }
                p.setAge(age);
                if (p.getGender() == null || p.getGender().isBlank()) p.setGender("M");
                if (p.getBerthPreference() == null || p.getBerthPreference().isBlank()) {
                    p.setBerthPreference(age >= 60 && !"CC".equals(cls) ? "LOWER" : defaultPref);
                }
                clean.add(p);
            }
            return clean;
        }
        String leadName = validatePassengerName(req.getPassengerName());
        int leadAge = req.getPassengerAge() != null ? req.getPassengerAge() : 28;
        if (leadAge < 1 || leadAge > 120) {
            throw new IllegalArgumentException("Passenger age must be between 1 and 120");
        }
        int count = req.getSeatsBooked() != null ? req.getSeatsBooked() : 1;
        List<TatkalBookingRequest.PassengerInput> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            TatkalBookingRequest.PassengerInput p = new TatkalBookingRequest.PassengerInput();
            p.setPassengerName(count == 1 ? leadName : leadName + " Guest " + (i + 1));
            p.setAge(leadAge);
            p.setGender(req.getPassengerGender() != null && !req.getPassengerGender().isBlank() ? req.getPassengerGender() : "M");
            p.setBerthPreference(req.getBerthPreference() != null && !req.getBerthPreference().isBlank()
                    ? req.getBerthPreference()
                    : (leadAge >= 60 && !"CC".equals(cls) ? "LOWER" : defaultPref));
            list.add(p);
        }
        return list;
    }

    private String validatePassengerName(String raw) {
        String clean = raw != null ? raw.trim().replaceAll("\\s+", " ") : "";
        if (!PAX_NAME_PATTERN.matcher(clean).matches()) {
            throw new IllegalArgumentException(
                    "Passenger name must be 2-50 characters and contain only letters, spaces, dots, hyphens, or apostrophes");
        }
        return clean;
    }

    private void allocateTatkalBerths(
            TatkalReservation entity,
            List<TatkalPassengerAllocation> paxEntities,
            List<TatkalBookingRequest.PassengerInput> inputs,
            String cls,
            Set<String> occupied) {
        String coach = tatkalCoachName(cls);
        int perCoach = switch (cls) {
            case "3A" -> 64;
            case "2A" -> 48;
            case "1A" -> 24;
            case "CC" -> 78;
            default -> 72;
        };

        StringBuilder berths = new StringBuilder();
        StringBuilder summary = new StringBuilder();

        for (int i = 0; i < inputs.size(); i++) {
            TatkalBookingRequest.PassengerInput in = inputs.get(i);
            String desired = in.getAge() != null && in.getAge() >= 60 ? "LOWER" : normalizePref(cls, in.getBerthPreference());

            int chosenBerth = -1;
            String chosenType = desired;
            // Scan Tatkal coach + overflow coach
            for (int c = 0; c < 3 && chosenBerth == -1; c++) {
                String coachName = tatkalCoachName(cls, c);
                for (int b = 1; b <= perCoach; b++) {
                    String key = coachName + "-" + b;
                    String actualType = berthTypeFor(cls, b);
                    if (!occupied.contains(key) && actualType.equalsIgnoreCase(desired)) {
                        coach = coachName;
                        chosenBerth = b;
                        chosenType = actualType;
                        break;
                    }
                }
            }
            // Fallback any free berth
            for (int c = 0; c < 3 && chosenBerth == -1; c++) {
                String coachName = tatkalCoachName(cls, c);
                for (int b = 1; b <= perCoach; b++) {
                    String key = coachName + "-" + b;
                    if (!occupied.contains(key)) {
                        coach = coachName;
                        chosenBerth = b;
                        chosenType = berthTypeFor(cls, b);
                        break;
                    }
                }
            }
            if (chosenBerth == -1) {
                chosenBerth = (occupied.size() % perCoach) + 1;
                chosenType = berthTypeFor(cls, chosenBerth);
            }

            occupied.add(coach + "-" + chosenBerth);

            TatkalPassengerAllocation pa = buildPassengerAllocation(entity, in);
            pa.setCoachNumber(coach);
            pa.setBerthNumber(String.valueOf(chosenBerth));
            pa.setBerthType(chosenType);
            pa.setPassengerStatus("CONFIRMED");
            pa.setWaitlistPosition(null);
            paxEntities.add(pa);

            if (i > 0) {
                berths.append(", ");
                summary.append(", ");
            }
            berths.append(chosenBerth);
            summary.append(coach).append("-").append(chosenBerth).append(" (").append(chosenType).append(")");
        }

        entity.setCoachNumber(paxEntities.get(0).getCoachNumber());
        entity.setBerthNumber(berths.toString());
        entity.setBerthType(paxEntities.get(0).getBerthType());
        entity.setAllocatedBerthsSummary(summary.toString());
    }

    private int upgradeWaitlistedTatkal(String trainNumber, LocalDate journeyDate, String coachClass, int freedSeats) {
        List<TatkalReservation> queue = tatkalRepository
                .findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                        trainNumber, journeyDate, coachClass, "TATKAL_WAITLIST", CANCELLED_STATUS);
        if (queue.isEmpty()) {
            return freedSeats;
        }
        int remaining = freedSeats;
        boolean upgradedAny = false;
        for (TatkalReservation candidate : queue) {
            int needed = candidate.getSeatsBooked() != null ? candidate.getSeatsBooked() : 1;
            if (needed > remaining) {
                continue;
            }
            List<TatkalReservation> existing = tatkalRepository
                    .findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                            trainNumber, journeyDate, coachClass, CANCELLED_STATUS);
            Set<String> occupied = collectOccupiedBerths(existing);

            List<TatkalBookingRequest.PassengerInput> inputs = new ArrayList<>();
            for (TatkalPassengerAllocation pa : candidate.getPassengers()) {
                TatkalBookingRequest.PassengerInput pi = new TatkalBookingRequest.PassengerInput();
                pi.setPassengerName(pa.getPassengerName());
                pi.setAge(pa.getAge());
                pi.setGender(pa.getGender());
                pi.setBerthPreference(pa.getBerthPreference());
                inputs.add(pi);
            }
            List<TatkalPassengerAllocation> upgraded = new ArrayList<>();
            allocateTatkalBerths(candidate, upgraded, inputs, coachClass, occupied);
            candidate.getPassengers().clear();
            candidate.getPassengers().addAll(upgraded);
            candidate.setBookingType("TATKAL");
            candidate.setWaitlistNumber(null);
            candidate.setConfirmationProbability(100);
            if (!"PENDING_PAYMENT".equalsIgnoreCase(candidate.getStatus())) {
                candidate.setStatus("CONFIRMED");
            }
            TatkalReservation savedUpgraded = tatkalRepository.save(candidate);
            if (tatkalEventPublisher != null) {
                tatkalEventPublisher.publishTatkalUpgraded(savedUpgraded);
            }
            remaining -= needed;
            upgradedAny = true;
            if (remaining <= 0) {
                break;
            }
        }
        if (upgradedAny) {
            renumberTqwl(trainNumber, journeyDate, coachClass);
        }
        return remaining;
    }

    private void renumberTqwl(String trainNumber, LocalDate journeyDate, String coachClass) {
        List<TatkalReservation> queue = tatkalRepository
                .findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                        trainNumber, journeyDate, coachClass, "TATKAL_WAITLIST", CANCELLED_STATUS);
        int pos = 1;
        for (TatkalReservation r : queue) {
            if (!"TATKAL_WAITLIST".equalsIgnoreCase(r.getBookingType())) {
                continue;
            }
            r.setWaitlistNumber(pos);
            r.setConfirmationProbability(Math.max(15, 70 - (pos - 1) * 6));
            r.setBerthNumber("TQWL-" + pos);
            r.setAllocatedBerthsSummary("TQWL #" + pos);
            for (TatkalPassengerAllocation pa : r.getPassengers()) {
                pa.setWaitlistPosition(pos);
                pa.setBerthNumber("TQWL-" + pos);
            }
            tatkalRepository.save(r);
            pos++;
        }
    }

    private Set<String> collectOccupiedBerths(List<TatkalReservation> active) {
        Set<String> occupied = new LinkedHashSet<>();
        for (TatkalReservation r : active) {
            for (TatkalPassengerAllocation pa : r.getPassengers()) {
                if (!"CANCELLED".equalsIgnoreCase(pa.getPassengerStatus())
                        && pa.getCoachNumber() != null && pa.getBerthNumber() != null
                        && pa.getBerthNumber().chars().allMatch(Character::isDigit)) {
                    occupied.add(pa.getCoachNumber() + "-" + pa.getBerthNumber());
                }
            }
        }
        return occupied;
    }

    private TatkalPassengerAllocation buildPassengerAllocation(
            TatkalReservation parent, TatkalBookingRequest.PassengerInput in) {
        TatkalPassengerAllocation pa = new TatkalPassengerAllocation();
        pa.setTatkalReservation(parent);
        pa.setPassengerName(in.getPassengerName().trim());
        pa.setAge(in.getAge());
        pa.setGender(in.getGender());
        pa.setBerthPreference(in.getBerthPreference());
        return pa;
    }

    private void applyTatkalFareBreakdown(TatkalReservation entity, TrainDTO train, String cls, int seats) {
        DynamicFareQuoteDTO quote = null;
        try {
            quote = trainFeignClient.getFareQuote(
                    train.getTrainNumber(),
                    entity.getBoardingStation(),
                    entity.getDestinationStation(),
                    cls,
                    entity.getJourneyDate(),
                    true);
        } catch (Exception ignored) {
        }

        if (quote != null && quote.getClassUnitFare() > 0) {
            if (quote.getBoardingStation() != null && !quote.getBoardingStation().isBlank()) {
                entity.setBoardingStation(quote.getBoardingStation());
            }
            if (quote.getDestinationStation() != null && !quote.getDestinationStation().isBlank()) {
                entity.setDestinationStation(quote.getDestinationStation());
            }
            double classUnitFare = quote.getClassUnitFare();
            double baseFare = classUnitFare * seats;
            double surcharge = (quote.getTatkalSurchargePerSeat() > 0
                    ? quote.getTatkalSurchargePerSeat()
                    : calculateTatkalSurchargePerSeat(cls, classUnitFare)) * seats;
            double gst = "SL".equals(cls) ? 0.0 : Math.round((baseFare + surcharge) * 0.05);
            double convenience = "SL".equals(cls) ? 15.0 : 30.0;

            entity.setBaseFare(baseFare);
            entity.setTatkalSurcharge(surcharge);
            entity.setGstAmount(gst);
            entity.setConvenienceFee(convenience);
            entity.setTotalFare(baseFare + surcharge + gst + convenience);
            entity.setDynamicMultiplier(quote.getDynamicMultiplier());
            entity.setPricingTier(quote.getPricingTier());
            entity.setPricingNote(quote.getPricingReason());
            return;
        }

        double unitFare = train.getFare() != null ? train.getFare() : 500.0;
        double multiplier = switch (cls) {
            case "CC" -> 1.5;
            case "3A" -> 2.1;
            case "2A" -> 3.4;
            case "1A" -> 5.5;
            default -> 1.0;
        };
        double classUnitFare = Math.round(unitFare * multiplier);
        double baseFare = classUnitFare * seats;
        double surcharge = calculateTatkalSurchargePerSeat(cls, classUnitFare) * seats;
        double gst = "SL".equals(cls) ? 0.0 : Math.round((baseFare + surcharge) * 0.05);
        double convenience = "SL".equals(cls) ? 15.0 : 30.0;

        entity.setBaseFare(baseFare);
        entity.setTatkalSurcharge(surcharge);
        entity.setGstAmount(gst);
        entity.setConvenienceFee(convenience);
        entity.setTotalFare(baseFare + surcharge + gst + convenience);
        entity.setDynamicMultiplier(1.0);
        entity.setPricingTier("STANDARD");
    }

    private String normalizeClass(String coachClass) {
        if (coachClass == null || coachClass.isBlank()) return "SL";
        return switch (coachClass.trim().toUpperCase()) {
            case "3A", "2A", "1A", "CC", "SL" -> coachClass.trim().toUpperCase();
            default -> "SL";
        };
    }

    private String normalizePref(String cls, String pref) {
        if ("CC".equals(cls)) {
            return (pref != null && pref.equalsIgnoreCase("AISLE")) ? "AISLE" : "WINDOW";
        }
        if (pref == null || pref.isBlank() || "NO_PREF".equalsIgnoreCase(pref)) return "LOWER";
        return pref.trim().toUpperCase();
    }

    private String tatkalCoachName(String cls) {
        return tatkalCoachName(cls, 0);
    }

    private String tatkalCoachName(String cls, int offset) {
        return switch (cls) {
            case "3A" -> "B" + (5 + offset);
            case "2A" -> "A" + (3 + offset);
            case "1A" -> "H" + (2 + offset);
            case "CC" -> "C" + (3 + offset);
            default -> "S" + (6 + offset);
        };
    }

    private String berthTypeFor(String cls, int berthNumber) {
        return switch (cls) {
            case "CC" -> {
                int pos = ((berthNumber - 1) % 5) + 1;
                yield (pos == 1 || pos == 5) ? "WINDOW" : (pos == 2 ? "MIDDLE" : "AISLE");
            }
            case "1A" -> {
                int pos = ((berthNumber - 1) % 4) + 1;
                yield (pos == 1 || pos == 3) ? "LOWER" : "UPPER";
            }
            case "2A" -> {
                int pos = ((berthNumber - 1) % 6) + 1;
                yield switch (pos) {
                    case 1, 3 -> "LOWER";
                    case 2, 4 -> "UPPER";
                    case 5 -> "SIDE_LOWER";
                    default -> "SIDE_UPPER";
                };
            }
            default -> {
                int pos = ((berthNumber - 1) % 8) + 1;
                yield switch (pos) {
                    case 1, 4 -> "LOWER";
                    case 2, 5 -> "MIDDLE";
                    case 3, 6 -> "UPPER";
                    case 7 -> "SIDE_LOWER";
                    default -> "SIDE_UPPER";
                };
            }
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

    private String resolveAuthenticatedUsername(String fallback) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getName() != null && !auth.getName().isBlank()
                && !"anonymousUser".equalsIgnoreCase(auth.getName())) {
            return auth.getName();
        }
        return fallback;
    }
}
