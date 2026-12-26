package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.railwayBooking.Service.TatkalService;

@Component
public class TatkalPaymentSucceededConsumer {

    private static final Logger log = LoggerFactory.getLogger(TatkalPaymentSucceededConsumer.class);

    @Autowired
    private TatkalService tatkalService;

    @RabbitListener(queues = RabbitMQConfig.TATKAL_PAYMENT_SUCCEEDED_QUEUE)
    public void onPaymentSucceeded(RailwayEvent event) {
        if (event == null || event.getReservationId() == null) {
            return;
        }
        try {
            String result = tatkalService.confirmTatkalIdempotent(event.getReservationId());
            log.info("RabbitMQ TatkalPaymentSucceededConsumer processed tatkalId={}: {}",
                    event.getReservationId(), result);
        } catch (Exception ex) {
            log.error("Failed to confirm Tatkal {} from RabbitMQ: {}",
                    event.getReservationId(), ex.getMessage());
            throw ex;
        }
    }
}
