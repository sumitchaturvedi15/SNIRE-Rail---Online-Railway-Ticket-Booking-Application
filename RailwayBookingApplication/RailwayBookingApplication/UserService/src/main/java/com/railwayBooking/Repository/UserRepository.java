package com.railwayBooking.Repository;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import com.railwayBooking.Component.User;

public interface UserRepository extends JpaRepository<User,Long> {
	Optional<User> findByEmail(String email);
	User findByUserName(String userName);
	Optional<User> findFirstByEmailIgnoreCase(String email);
	Optional<User> findFirstByUserNameIgnoreCase(String userName);
}
