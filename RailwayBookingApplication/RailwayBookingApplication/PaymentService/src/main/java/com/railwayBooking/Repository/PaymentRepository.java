package com.railwayBooking.Repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railwayBooking.Entity.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Payment findByOrderId(String orderId);

    List<Payment> findByReservationIdAndBookingCategory(Long reservationId, String bookingCategory);

    List<Payment> findByReservationIdOrderByPaymentIdDesc(Long reservationId);

    List<Payment> findByReservationIdAndBookingCategoryOrderByPaymentIdDesc(Long reservationId, String bookingCategory);

    List<Payment> findTop50ByOrderByPaymentIdDesc();

    Optional<Payment> findFirstByReservationIdAndPaymentStatusOrderByPaymentIdDesc(
            Long reservationId, String paymentStatus);

    Optional<Payment> findFirstByReservationIdAndBookingCategoryAndPaymentStatusOrderByPaymentIdDesc(
            Long reservationId, String bookingCategory, String paymentStatus);
}
