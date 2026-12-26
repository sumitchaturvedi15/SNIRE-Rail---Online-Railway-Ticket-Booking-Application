package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.railwayBooking.Entity.Reservation;

@Component
public class BookingEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(BookingEventPublisher.class);

    @Autowired(required = false)
    private RabbitTemplate rabbitTemplate;

    public void publishBookingCreated(Reservation r) {
        publish("BOOKING_CREATED", RabbitMQConfig.RK_BOOKING_CREATED_REGULAR, r);
    }

    public void publishBookingConfirmed(Reservation r) {
        publish("BOOKING_CONFIRMED", RabbitMQConfig.RK_BOOKING_CONFIRMED_REGULAR, r);
    }

    public void publishBookingUpgraded(Reservation r) {
        publish("BOOKING_UPGRADED", RabbitMQConfig.RK_BOOKING_UPGRADED_REGULAR, r);
    }

    public void publishBookingCancelled(Reservation r) {
        publish("BOOKING_CANCELLED", RabbitMQConfig.RK_BOOKING_CANCELLED_REGULAR, r);
    }

    private void publish(String eventType, String routingKey, Reservation r) {
        if (rabbitTemplate == null || r == null) {
            return;
        }
        RailwayEvent event = new RailwayEvent();
        event.setEventType(eventType);
        event.setBookingCategory("REGULAR");
        event.setReservationId(r.getReservationId());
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
