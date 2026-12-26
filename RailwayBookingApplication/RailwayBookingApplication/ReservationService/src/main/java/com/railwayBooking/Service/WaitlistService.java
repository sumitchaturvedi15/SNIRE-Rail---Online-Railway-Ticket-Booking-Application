package com.railwayBooking.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.DTO.AllocationResult;
import com.railwayBooking.Entity.PassengerAllocation;
import com.railwayBooking.Entity.Reservation;
import com.railwayBooking.Messaging.BookingEventPublisher;
import com.railwayBooking.Repository.ReservationRepository;

/**
 * Manages RAC and Waitlist queues + automatic IRCTC-style WL -> RAC -> CONFIRMED upgrades on cancellation.
 */
@Service
public class WaitlistService {

    public static final int MAX_RAC_PER_CLASS = 10;
    public static final int MAX_WL_PER_CLASS = 20;
    private static final List<String> CANCELLED_STATUS = List.of("CANCELLED");

    @Autowired
    private ReservationRepository repo;

    @Autowired
    private BerthAllocationService berthAlloc;

    @Autowired(required = false)
    private BookingEventPublisher bookingEventPublisher;

    public int getNextRacNumber(String trainNumber, LocalDate journeyDate, String coachClass) {
        long count = repo.countByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotIn(
                trainNumber, journeyDate, coachClass, "RAC", CANCELLED_STATUS);
        return (int) count + 1;
    }

    public int getNextWaitlistNumber(String trainNumber, LocalDate journeyDate, String coachClass) {
        long count = repo.countByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotIn(
                trainNumber, journeyDate, coachClass, "WAITLIST", CANCELLED_STATUS);
        return (int) count + 1;
    }

    public int calculateConfirmationProbability(String bookingType, Integer queuePos) {
        if (bookingType == null || "GENERAL".equalsIgnoreCase(bookingType) || "TATKAL".equalsIgnoreCase(bookingType)) {
            return 100;
        }
        int pos = queuePos != null ? queuePos : 1;
        if ("RAC".equalsIgnoreCase(bookingType)) {
            return Math.max(65, Math.min(95, 94 - (pos - 1) * 3));
        }
        return Math.max(12, Math.min(82, 80 - (pos - 1) * 4));
    }

    @Transactional
    public boolean processUpgrade(String trainNumber, LocalDate journeyDate, String coachClass, int freedSeatsCount) {
        return processUpgradeReturningRemaining(trainNumber, journeyDate, coachClass, freedSeatsCount) == 0;
    }

    /**
     * Upgrades RAC -> CONFIRMED (allocating physical berth) and WL -> RAC after a confirmed cancellation.
     *
     * @return number of freed seats NOT absorbed by RAC/WL that should be restored to TrainService.
     */
    @Transactional
    public int processUpgradeReturningRemaining(String trainNumber, LocalDate journeyDate, String coachClass, int freedSeatsCount) {
        if (journeyDate == null || coachClass == null || freedSeatsCount <= 0) {
            return Math.max(0, freedSeatsCount);
        }
        List<Reservation> racQueue = repo
                .findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                        trainNumber, journeyDate, coachClass, "RAC", CANCELLED_STATUS);

        if (racQueue.isEmpty()) {
            // Check if any Waitlist exists even without RAC
            List<Reservation> wlQueue = repo
                    .findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                            trainNumber, journeyDate, coachClass, "WAITLIST", CANCELLED_STATUS);
            if (wlQueue.isEmpty()) {
                return freedSeatsCount;
            }
            int remaining = freedSeatsCount;
            boolean promotedAny = false;
            for (Reservation candidate : wlQueue) {
                int needed = candidate.getSeatsBooked() != null ? candidate.getSeatsBooked() : 1;
                if (needed <= remaining) {
                    promoteToConfirmed(candidate, trainNumber, journeyDate, coachClass);
                    remaining -= needed;
                    promotedAny = true;
                }
                if (remaining <= 0) {
                    break;
                }
            }
            if (promotedAny) {
                renumberQueue(trainNumber, journeyDate, coachClass, "WAITLIST");
            }
            return remaining;
        }

        int remaining = freedSeatsCount;

        for (Reservation rac : racQueue) {
            int needed = rac.getSeatsBooked() != null ? rac.getSeatsBooked() : 1;
            if (needed <= remaining) {
                promoteToConfirmed(rac, trainNumber, journeyDate, coachClass);
                remaining -= needed;

                // Promote oldest Waitlist into vacated RAC slot
                List<Reservation> wlQueue = repo
                        .findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                                trainNumber, journeyDate, coachClass, "WAITLIST", CANCELLED_STATUS);
                if (!wlQueue.isEmpty()) {
                    Reservation wlFirst = wlQueue.get(0);
                    int nextRac = getNextRacNumber(trainNumber, journeyDate, coachClass);
                    wlFirst.setBookingType("RAC");
                    wlFirst.setWaitlistNumber(nextRac);
                    wlFirst.setConfirmationProbability(calculateConfirmationProbability("RAC", nextRac));
                    if ("WAITLIST".equalsIgnoreCase(wlFirst.getStatus())) {
                        wlFirst.setStatus("RAC");
                    }
                    if (wlFirst.getPassengers() != null) {
                        for (PassengerAllocation pa : wlFirst.getPassengers()) {
                            pa.setPassengerStatus("RAC");
                            pa.setBerthType("RAC_SIDE_LOWER");
                            pa.setBerthNumber("RAC-" + nextRac);
                            pa.setWaitlistPosition(nextRac);
                        }
                    }
                    wlFirst.setAllocatedBerthsSummary("RAC-" + nextRac + " (Side Lower Shared)");
                    Reservation savedWl = repo.save(wlFirst);
                    if (bookingEventPublisher != null) {
                        bookingEventPublisher.publishBookingUpgraded(savedWl);
                    }
                    renumberQueue(trainNumber, journeyDate, coachClass, "WAITLIST");
                }
            }
            if (remaining <= 0) {
                break;
            }
        }

        renumberQueue(trainNumber, journeyDate, coachClass, "RAC");
        return remaining;
    }

    @Transactional
    public void renumberQueue(String trainNumber, LocalDate journeyDate, String coachClass, String bookingType) {
        if (journeyDate == null || coachClass == null) {
            return;
        }
        List<Reservation> queue = repo
                .findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
                        trainNumber, journeyDate, coachClass, bookingType, CANCELLED_STATUS);
        int pos = 1;
        for (Reservation r : queue) {
            if (!bookingType.equalsIgnoreCase(r.getBookingType())) {
                continue;
            }
            r.setWaitlistNumber(pos);
            r.setConfirmationProbability(calculateConfirmationProbability(bookingType, pos));
            if (r.getPassengers() != null) {
                for (PassengerAllocation pa : r.getPassengers()) {
                    pa.setWaitlistPosition(pos);
                    pa.setBerthNumber(("RAC".equals(bookingType) ? "RAC-" : "WL-") + pos);
                }
            }
            r.setAllocatedBerthsSummary(("RAC".equals(bookingType) ? "RAC-" : "WL-") + pos);
            repo.save(r);
            pos++;
        }
    }

    private void promoteToConfirmed(Reservation candidate, String trainNumber, LocalDate journeyDate, String coachClass) {
        List<Reservation> active = repo.findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
                trainNumber, journeyDate, coachClass, CANCELLED_STATUS);
        Set<String> occupied = berthAlloc.collectOccupiedBerths(active);

        List<BerthAllocationService.PassengerSpec> specs = new java.util.ArrayList<>();
        if (candidate.getPassengers() != null && !candidate.getPassengers().isEmpty()) {
            for (PassengerAllocation pa : candidate.getPassengers()) {
                specs.add(new BerthAllocationService.PassengerSpec(
                        pa.getPassengerName(), pa.getAge(), pa.getGender(), pa.getBerthPreference()));
            }
        } else {
            int count = candidate.getSeatsBooked() != null ? candidate.getSeatsBooked() : 1;
            for (int i = 0; i < count; i++) {
                specs.add(new BerthAllocationService.PassengerSpec(
                        candidate.getPassengerName(), candidate.getPassengerAge(), candidate.getPassengerGender(), candidate.getBerthPreference()));
            }
        }

        List<AllocationResult> results = berthAlloc.allocateGroup(coachClass, specs, occupied);
        if (!results.isEmpty()) {
            StringBuilder berthNums = new StringBuilder();
            StringBuilder summary = new StringBuilder();
            for (int i = 0; i < results.size(); i++) {
                AllocationResult ar = results.get(i);
                if (i > 0) {
                    berthNums.append(", ");
                    summary.append(", ");
                }
                berthNums.append(ar.getBerthNumber());
                summary.append(ar.getCoachNumber()).append("-").append(ar.getBerthNumber())
                        .append(" (").append(ar.getBerthType()).append(")");
                if (candidate.getPassengers() != null && i < candidate.getPassengers().size()) {
                    PassengerAllocation pa = candidate.getPassengers().get(i);
                    pa.setCoachNumber(ar.getCoachNumber());
                    pa.setBerthNumber(ar.getBerthNumber());
                    pa.setBerthType(ar.getBerthType());
                    pa.setPassengerStatus("CONFIRMED");
                    pa.setWaitlistPosition(null);
                }
            }
            candidate.setCoachNumber(results.get(0).getCoachNumber());
            candidate.setBerthNumber(berthNums.toString());
            candidate.setBerthType(results.get(0).getBerthType());
            candidate.setAllocatedBerthsSummary(summary.toString());
        }

        candidate.setBookingType("GENERAL");
        candidate.setWaitlistNumber(null);
        candidate.setConfirmationProbability(100);
        if (!"PENDING_PAYMENT".equalsIgnoreCase(candidate.getStatus())) {
            candidate.setStatus("CONFIRMED");
        }
        Reservation saved = repo.save(candidate);
        if (bookingEventPublisher != null) {
            bookingEventPublisher.publishBookingUpgraded(saved);
        }
    }
}
