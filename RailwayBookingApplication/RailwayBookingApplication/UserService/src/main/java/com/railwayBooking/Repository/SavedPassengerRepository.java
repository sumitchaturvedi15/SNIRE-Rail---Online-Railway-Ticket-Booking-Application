package com.railwayBooking.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railwayBooking.Component.SavedPassenger;

public interface SavedPassengerRepository extends JpaRepository<SavedPassenger, Long> {

    List<SavedPassenger> findByOwnerUsernameIgnoreCaseOrderByIdAsc(String ownerUsername);

    Optional<SavedPassenger> findByIdAndOwnerUsernameIgnoreCase(Long id, String ownerUsername);

    long countByOwnerUsernameIgnoreCase(String ownerUsername);
}
