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

import com.railwayBooking.Messaging.PaymentSucceededConsumer;
import com.railwayBooking.Messaging.RabbitMQConfig;
import com.railwayBooking.Messaging.RailwayEvent;

@SpringBootTest
class ReservationServiceApplicationTests {

	@Autowired
	private RabbitTemplate rabbitTemplate;

	@Autowired
	private AmqpAdmin amqpAdmin;

	@MockitoSpyBean
	private PaymentSucceededConsumer paymentSucceededConsumer;

	@Test
	void contextLoadsAndRoutesPaymentSucceededOverRabbitMq() {
		assertNotNull(amqpAdmin.getQueueInfo(RabbitMQConfig.RESERVATION_PAYMENT_SUCCEEDED_QUEUE));
		assertNotNull(amqpAdmin.getQueueInfo(RabbitMQConfig.DLQ_NAME));

		String evId = "it-pay-" + UUID.randomUUID();
		RailwayEvent event = new RailwayEvent();
		event.setEventId(evId);
		event.setEventType("PAYMENT_SUCCEEDED");
		event.setBookingCategory("REGULAR");
		event.setReservationId(-999999L);
		event.setOrderId("order_it_999");
		event.setStatus("SUCCESS");

		rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE_NAME, RabbitMQConfig.RK_PAYMENT_SUCCEEDED_REGULAR, event);

		verify(paymentSucceededConsumer, timeout(6000).atLeastOnce())
				.onPaymentSucceeded(argThat(e -> e != null && evId.equals(e.getEventId())));
	}

}
