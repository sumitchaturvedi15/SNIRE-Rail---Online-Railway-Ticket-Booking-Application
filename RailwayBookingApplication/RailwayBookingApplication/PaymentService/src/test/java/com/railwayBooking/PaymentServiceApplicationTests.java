package com.railwayBooking;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.railwayBooking.Messaging.BookingCancelledConsumer;
import com.railwayBooking.Messaging.RabbitMQConfig;
import com.railwayBooking.Messaging.RailwayEvent;

@SpringBootTest
class PaymentServiceApplicationTests {

	@Autowired
	private RabbitTemplate rabbitTemplate;

	@Autowired
	private AmqpAdmin amqpAdmin;

	@MockitoSpyBean
	private BookingCancelledConsumer bookingCancelledConsumer;

	@Test
	void contextLoadsAndConsumesBookingCancelledOverRabbitMq() {
		assertNotNull(amqpAdmin.getQueueInfo(RabbitMQConfig.PAYMENT_BOOKING_CANCELLED_QUEUE));
		assertNotNull(amqpAdmin.getQueueInfo(RabbitMQConfig.DLQ_NAME));

		String evId = "it-cancel-" + UUID.randomUUID();
		RailwayEvent event = new RailwayEvent();
		event.setEventId(evId);
		event.setEventType("BOOKING_CANCELLED");
		event.setBookingCategory("REGULAR");
		event.setReservationId(-999999L);
		event.setStatus("CANCELLED");

		rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE_NAME, "booking.cancelled.regular", event);

		verify(bookingCancelledConsumer, timeout(6000).atLeastOnce())
				.onBookingCancelled(argThat(e -> e != null && evId.equals(e.getEventId())));
	}

}
