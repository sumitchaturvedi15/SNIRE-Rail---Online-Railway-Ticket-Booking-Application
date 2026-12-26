package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.railwayBooking.Entity.TatkalReservation;

@Component
public class TatkalEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(TatkalEventPublisher.class);

    @Autowired(required = false)
    private RabbitTemplate rabbitTemplate;

    public void publishTatkalCreated(TatkalReservation r) {
        publish("TATKAL_BOOKING_CREATED", RabbitMQConfig.RK_BOOKING_CREATED_TATKAL, r);
    }

    public void publishTatkalConfirmed(TatkalReservation r) {
        publish("TATKAL_BOOKING_CONFIRMED", RabbitMQConfig.RK_BOOKING_CONFIRMED_TATKAL, r);
    }

    public void publishTatkalUpgraded(TatkalReservation r) {
        publish("TATKAL_BOOKING_UPGRADED", RabbitMQConfig.RK_BOOKING_UPGRADED_TATKAL, r);
    }

    public void publishTatkalCancelled(TatkalReservation r) {
        publish("TATKAL_BOOKING_CANCELLED", RabbitMQConfig.RK_BOOKING_CANCELLED_TATKAL, r);
    }

    private void publish(String eventType, String routingKey, TatkalReservation r) {
        if (rabbitTemplate == null || r == null) {
            return;
        }
        RailwayEvent event = new RailwayEvent();
        event.setEventType(eventType);
        event.setBookingCategory("TATKAL");
        event.setReservationId(r.getTatkalId());
        event.setPnrNumber(r.getPnrNumber());
        event.setTrainNumber(r.getTrainNumber());
        event.setCoachClass(r.getCoachClass());
        event.setSeatsBooked(r.getSeatsBooked());
        event.setTotalFare(r.getTotalFare());
        event.setBoardingStation(r.getBoardingStation());
        event.setDestinationStation(r.getDestinationStation());
        event.setStatus(r.getStatus());

        runAfterCommit(() -> {
            try {
                rabbitTemplate.convertAndSend(
                        RabbitMQConfig.EXCHANGE_NAME,
                        routingKey,
                        event,
                        new CorrelationData(event.getEventId()));
                log.info("Published {} to RabbitMQ ({}) for PNR={}", eventType, routingKey, event.getPnrNumber());
            } catch (Exception ex) {
                log.warn("RabbitMQ publish {} skipped/failed: {}", eventType, ex.getMessage());
            }
        });
    }

    private void runAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
