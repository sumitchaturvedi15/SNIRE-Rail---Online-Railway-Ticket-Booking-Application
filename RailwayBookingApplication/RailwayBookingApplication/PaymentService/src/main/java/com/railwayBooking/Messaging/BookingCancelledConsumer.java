package com.railwayBooking.Messaging;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.Entity.Payment;
import com.railwayBooking.Repository.PaymentRepository;

@Component
public class BookingCancelledConsumer {

    private static final Logger log = LoggerFactory.getLogger(BookingCancelledConsumer.class);

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired(required = false)
    private PaymentEventPublisher paymentEventPublisher;

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_BOOKING_CANCELLED_QUEUE)
    @Transactional
    public void onBookingCancelled(RailwayEvent event) {
        if (event == null || event.getReservationId() == null) {
            return;
        }
        String category = event.getBookingCategory() != null && !event.getBookingCategory().isBlank()
                ? event.getBookingCategory().trim().toUpperCase()
                : "REGULAR";
        List<Payment> payments = paymentRepository.findByReservationIdAndBookingCategory(
                event.getReservationId(), category);

        if ((payments == null || payments.isEmpty()) && "REGULAR".equals(category)) {
            List<Payment> allForReservation = paymentRepository.findByReservationIdOrderByPaymentIdDesc(event.getReservationId());
            if (allForReservation != null && !allForReservation.isEmpty()) {
                payments = new ArrayList<>();
                for (Payment candidate : allForReservation) {
                    if (candidate.getBookingCategory() == null || candidate.getBookingCategory().isBlank()
                            || "REGULAR".equalsIgnoreCase(candidate.getBookingCategory())) {
                        payments.add(candidate);
                    }
                }
            }
        }

        if (payments == null || payments.isEmpty()) {
            log.info("No payment records found to cancel/refund for {} reservationId={}", category, event.getReservationId());
            return;
        }

        for (Payment p : payments) {
            if ("PENDING".equalsIgnoreCase(p.getPaymentStatus())) {
                p.setPaymentStatus("CANCELLED");
                Payment saved = paymentRepository.save(p);
                if (paymentEventPublisher != null) {
                    paymentEventPublisher.publishPaymentCancelled(saved != null ? saved : p);
                }
                log.info("Marked PENDING payment {} as CANCELLED via RabbitMQ for {} #{}",
                        p.getOrderId(), category, event.getReservationId());
            } else if ("SUCCESS".equalsIgnoreCase(p.getPaymentStatus())) {
                p.setPaymentStatus("REFUND_INITIATED");
                Payment saved = paymentRepository.save(p);
                if (paymentEventPublisher != null) {
                    paymentEventPublisher.publishRefundInitiated(saved != null ? saved : p);
                }
                log.info("Marked SUCCESS payment {} as REFUND_INITIATED via RabbitMQ for {} #{}",
                        p.getOrderId(), category, event.getReservationId());
            }
        }
    }
}
