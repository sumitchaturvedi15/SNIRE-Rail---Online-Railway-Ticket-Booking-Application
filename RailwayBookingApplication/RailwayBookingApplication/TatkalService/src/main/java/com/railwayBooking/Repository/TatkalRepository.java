package com.railwayBooking.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railwayBooking.Entity.TatkalReservation;

import jakarta.persistence.LockModeType;

public interface TatkalRepository extends JpaRepository<TatkalReservation, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM TatkalReservation t WHERE t.tatkalId = :id")
    Optional<TatkalReservation> findWithLockByTatkalId(@Param("id") Long id);

    Optional<TatkalReservation> findByPnrNumber(String pnrNumber);

    List<TatkalReservation> findByTrainNumberAndJourneyDate(String trainNumber, LocalDate journeyDate);

    List<TatkalReservation> findByTrainNumberAndJourneyDateAndCoachClassAndStatusNotIn(
            String trainNumber, LocalDate journeyDate, String coachClass, List<String> statuses);

    List<TatkalReservation> findByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotInOrderByWaitlistNumberAsc(
            String trainNumber, LocalDate journeyDate, String coachClass, String bookingType, List<String> statuses);

    long countByTrainNumberAndJourneyDateAndCoachClassAndBookingTypeAndStatusNotIn(
            String trainNumber, LocalDate journeyDate, String coachClass, String bookingType, List<String> statuses);

    List<TatkalReservation> findByBookedByIgnoreCaseOrPassengerNameIgnoreCaseOrderByTatkalIdDesc(
            String bookedBy, String passengerName);
}
