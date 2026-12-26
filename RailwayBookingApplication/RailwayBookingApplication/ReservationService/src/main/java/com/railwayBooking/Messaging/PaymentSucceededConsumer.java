package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.railwayBooking.Service.ReservationService;

@Component
public class PaymentSucceededConsumer {

    private static final Logger log = LoggerFactory.getLogger(PaymentSucceededConsumer.class);

    @Autowired
    private ReservationService reservationService;

    @RabbitListener(queues = RabbitMQConfig.RESERVATION_PAYMENT_SUCCEEDED_QUEUE)
    public void onPaymentSucceeded(RailwayEvent event) {
        if (event == null || event.getReservationId() == null) {
            return;
        }
        try {
            String result = reservationService.confirmReservationIdempotent(event.getReservationId());
            log.info("RabbitMQ PaymentSucceededConsumer processed reservationId={}: {}",
                    event.getReservationId(), result);
        } catch (Exception ex) {
            log.error("Failed to confirm reservation {} from RabbitMQ: {}",
                    event.getReservationId(), ex.getMessage());
            throw ex;
        }
    }
}
