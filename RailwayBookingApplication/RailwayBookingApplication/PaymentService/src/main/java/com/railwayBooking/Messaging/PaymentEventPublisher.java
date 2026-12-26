package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.railwayBooking.Entity.Payment;

@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    @Autowired(required = false)
    private RabbitTemplate rabbitTemplate;

    public void publishOrderCreated(Payment payment) {
        if (rabbitTemplate == null || payment == null) {
            return;
        }
        RailwayEvent event = buildPaymentEvent("PAYMENT_ORDER_CREATED", payment, payment.getPaymentStatus());
        sendAfterCommit(RabbitMQConfig.RK_PAYMENT_ORDER_CREATED, event);
    }

    public void publishPaymentSucceeded(Payment payment) {
        if (rabbitTemplate == null || payment == null) {
            return;
        }
        RailwayEvent event = buildPaymentEvent("PAYMENT_SUCCEEDED", payment, "SUCCESS");
        String routingKey = "TATKAL".equalsIgnoreCase(event.getBookingCategory())
                ? RabbitMQConfig.RK_PAYMENT_SUCCEEDED_TATKAL
                : RabbitMQConfig.RK_PAYMENT_SUCCEEDED_REGULAR;
        sendAfterCommit(routingKey, event);
    }

    public void publishPaymentCancelled(Payment payment) {
        if (rabbitTemplate == null || payment == null) {
            return;
        }
        RailwayEvent event = buildPaymentEvent("PAYMENT_CANCELLED", payment, "CANCELLED");
        sendAfterCommit(RabbitMQConfig.RK_PAYMENT_CANCELLED, event);
    }

    public void publishRefundInitiated(Payment payment) {
        if (rabbitTemplate == null || payment == null) {
            return;
        }
        RailwayEvent event = buildPaymentEvent("PAYMENT_REFUND_INITIATED", payment, "REFUND_INITIATED");
        sendAfterCommit(RabbitMQConfig.RK_PAYMENT_REFUND_INITIATED, event);
    }

    private RailwayEvent buildPaymentEvent(String eventType, Payment payment, String status) {
        RailwayEvent event = new RailwayEvent();
        event.setEventType(eventType);
        String category = payment.getBookingCategory() != null && !payment.getBookingCategory().isBlank()
                ? payment.getBookingCategory().trim().toUpperCase()
                : "REGULAR";
        event.setBookingCategory(category);
        event.setReservationId(payment.getReservationId());
        event.setOrderId(payment.getOrderId());
        event.setPaymentId(payment.getRazorpayPaymentId());
        event.setTotalFare(payment.getAmount());
        event.setStatus(status);
        return event;
    }

    private void sendAfterCommit(String routingKey, RailwayEvent event) {
        runAfterCommit(() -> {
            try {
                rabbitTemplate.convertAndSend(
                        RabbitMQConfig.EXCHANGE_NAME,
                        routingKey,
                        event,
                        new CorrelationData(event.getEventId()));
                log.info("Published {} to RabbitMQ ({}) for reservationId={}",
                        event.getEventType(), routingKey, event.getReservationId());
            } catch (Exception ex) {
                log.warn("RabbitMQ publish {} skipped/failed: {}", event.getEventType(), ex.getMessage());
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
