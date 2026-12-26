package com.railwayBooking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.railwayBooking.Messaging.RabbitMQConfig;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Messaging.TrainDemandTracker;

@SpringBootTest
class TrainServiceApplicationTests {

	@Autowired
	private RabbitTemplate rabbitTemplate;

	@Autowired
	private AmqpAdmin amqpAdmin;

	@Autowired
	private TrainDemandTracker demandTracker;

	@Test
	void contextLoadsAndConsumesLiveRabbitMqEvents() throws InterruptedException {
		assertNotNull(amqpAdmin.getQueueInfo(RabbitMQConfig.TRAIN_DEMAND_EVENTS_QUEUE));
		assertNotNull(amqpAdmin.getQueueInfo(RabbitMQConfig.DLQ_NAME));

		String bookingEvId = "it-booking-" + UUID.randomUUID();
		String testTrain = "IT-" + UUID.randomUUID().toString().substring(0, 6);
		RailwayEvent bookingEvent = new RailwayEvent();
		bookingEvent.setEventId(bookingEvId);
		bookingEvent.setEventType("BOOKING_CREATED");
		bookingEvent.setBookingCategory("REGULAR");
		bookingEvent.setTrainNumber(testTrain);
		bookingEvent.setSeatsBooked(2);
		bookingEvent.setPnrNumber("PNR-IT-1");

		String refundEvId = "it-refund-" + UUID.randomUUID();
		RailwayEvent refundEvent = new RailwayEvent();
		refundEvent.setEventId(refundEvId);
		refundEvent.setEventType("PAYMENT_REFUND_INITIATED");
		refundEvent.setBookingCategory("REGULAR");
		refundEvent.setReservationId(-999L);
		refundEvent.setStatus("REFUND_INITIATED");

		rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE_NAME, "booking.created.regular", bookingEvent);
		rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE_NAME, "payment.refund.initiated", refundEvent);

		long deadline = System.currentTimeMillis() + 6000;
		boolean sawBooking = false;
		boolean sawRefund = false;
		while (System.currentTimeMillis() < deadline && (!sawBooking || !sawRefund)) {
			sawBooking = demandTracker.getRecentEvents().stream().anyMatch(e -> bookingEvId.equals(e.getEventId()));
			sawRefund = demandTracker.getRecentEvents().stream().anyMatch(e -> refundEvId.equals(e.getEventId()));
			if (!sawBooking || !sawRefund) {
				Thread.sleep(100);
			}
		}

		assertTrue(sawBooking, "Expected TrainService RabbitMQ consumer to receive booking.created.regular");
		assertTrue(sawRefund, "Expected TrainService RabbitMQ consumer to receive payment.refund.initiated");
		assertEquals(2, demandTracker.getRecentBookingVelocity(testTrain));
	}

}
