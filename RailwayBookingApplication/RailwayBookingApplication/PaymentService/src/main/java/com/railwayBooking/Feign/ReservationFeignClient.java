package com.railwayBooking.Feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;

@FeignClient(
        name = "reservation-service",
        url = "${services.reservation.url:http://localhost:8084}")
public interface ReservationFeignClient {

	@PutMapping("/reservation/confirm/{reservationId}")
	String confirmReservation(
	        @PathVariable("reservationId") Long reservationId);
}
