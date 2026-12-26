package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.railwayBooking.Entity.Train;

@Component
public class TrainDemandEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TrainDemandEventConsumer.class);

    @Autowired
    private TrainDemandTracker demandTracker;

    @Autowired(required = false)
    private RabbitTemplate rabbitTemplate;

    @RabbitListener(queues = RabbitMQConfig.TRAIN_DEMAND_EVENTS_QUEUE)
    public void onBookingEvent(RailwayEvent event) {
        if (event == null) {
            return;
        }
        demandTracker.recordEvent(event);
        log.info("TrainService consumed RabbitMQ event: type={}, train={}, pnr={}, velocity={}",
                event.getEventType(),
                event.getTrainNumber(),
                event.getPnrNumber(),
                demandTracker.getRecentBookingVelocity(event.getTrainNumber()));
    }

    public void publishTrainInventoryUpdated(Train train, String reason) {
        if (rabbitTemplate == null || train == null) {
            return;
        }
        RailwayEvent event = new RailwayEvent();
        event.setEventType("TRAIN_INVENTORY_UPDATED");
        event.setTrainNumber(train.getTrainNumber());
        event.setSeatsBooked(train.getAvailableSeats());
        event.setTotalFare(train.getFare());
        event.setStatus(reason);

        Runnable sendAction = () -> {
            try {
                rabbitTemplate.convertAndSend(
                        RabbitMQConfig.EXCHANGE_NAME,
                        RabbitMQConfig.RK_TRAIN_INVENTORY_UPDATED,
                        event,
                        new CorrelationData(event.getEventId()));
            } catch (Exception ex) {
                log.warn("RabbitMQ publishTrainInventoryUpdated skipped/failed: {}", ex.getMessage());
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    sendAction.run();
                }
            });
        } else {
            sendAction.run();
        }
    }
}
