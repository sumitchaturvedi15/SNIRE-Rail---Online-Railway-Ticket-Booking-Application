package com.railwayBooking.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.railwayBooking.Entity.Train;

import jakarta.persistence.LockModeType;

public interface TrainRepository extends JpaRepository<Train, Long> {
    List<Train> findBySourceAndDestination(String source, String destination);

    List<Train> findBySourceIgnoreCaseAndDestinationIgnoreCase(String source, String destination);

    Optional<Train> findByTrainNumber(String trainNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Train t WHERE t.trainNumber = :trainNumber")
    Optional<Train> findWithLockByTrainNumber(@Param("trainNumber") String trainNumber);
}
