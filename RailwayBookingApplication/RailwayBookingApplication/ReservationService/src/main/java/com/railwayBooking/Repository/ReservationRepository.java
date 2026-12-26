package com.railwayBooking.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railwayBooking.Entity.Reservation;

import jakarta.persistence.LockModeType;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.reservationId = :id")
    Optional<Reservation> findWithLockByReservationId(@Param("id") Long id);

    Optional<Reservation> findByPnrNumber(String pnrNumber);

    List<Reservation> findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
            String trainNumber, LocalDate journeyDate, String coachClass, List<String> statuses);

    List<Reservation> findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
            String trainNumber, LocalDate journeyDate, String coachClass, String bookingType, List<String> statuses);

    List<Reservation> findByTrainNumberAndJourneyDateAndStatusOrderByWaitlistNumberAsc(
            String trainNumber, LocalDate journeyDate, String status);

    List<Reservation> findByStatusAndBookingType(String status, String bookingType);

    long countByTrainNumberAndJourneyDateAndCoachClassAndStatusIn(
            String trainNumber, LocalDate journeyDate, String coachClass, List<String> statuses);

    long countByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotIn(
            String trainNumber, LocalDate journeyDate, String coachClass, String bookingType, List<String> statuses);

    long countByTrainNumberAndJourneyDateAndStatus(String trainNumber, LocalDate journeyDate, String status);

    Optional<Reservation> findTopByTrainNumberAndJourneyDateAndStatusOrderByWaitlistNumberAsc(
            String trainNumber, LocalDate journeyDate, String status);

    List<Reservation> findByBookedByIgnoreCaseOrPassengerNameIgnoreCaseOrderByReservationIdDesc(
            String bookedBy, String passengerName);
}
