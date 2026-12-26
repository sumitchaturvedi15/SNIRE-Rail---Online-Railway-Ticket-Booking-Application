package com.railwayBooking.Messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration
@EnableRabbit
public class RabbitMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitMQConfig.class);

    public static final String EXCHANGE_NAME = "snire.railway.exchange";
    public static final String DLX_NAME = "snire.railway.dlx";
    public static final String DLQ_NAME = "snire.railway.dlq";

    public static final String TATKAL_PAYMENT_SUCCEEDED_QUEUE = "snire.tatkal.payment-succeeded.queue";
    public static final String RK_PAYMENT_SUCCEEDED_TATKAL = "payment.succeeded.tatkal";
    public static final String RK_BOOKING_CREATED_TATKAL = "booking.created.tatkal";
    public static final String RK_BOOKING_CONFIRMED_TATKAL = "booking.confirmed.tatkal";
    public static final String RK_BOOKING_UPGRADED_TATKAL = "booking.upgraded.tatkal";
    public static final String RK_BOOKING_CANCELLED_TATKAL = "booking.cancelled.tatkal";

    @Bean
    public TopicExchange railwayExchange() {
        return new TopicExchange(EXCHANGE_NAME, true, false);
    }

    @Bean
    public TopicExchange deadLetterExchange() {
        return new TopicExchange(DLX_NAME, true, false);
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DLQ_NAME).build();
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()).with("#");
    }

    @Bean
    public Queue tatkalPaymentSucceededQueue() {
        return QueueBuilder.durable(TATKAL_PAYMENT_SUCCEEDED_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX_NAME)
                .withArgument("x-dead-letter-routing-key", "dlq.tatkal")
                .build();
    }

    @Bean
    public Binding tatkalPaymentSucceededBinding() {
        return BindingBuilder.bind(tatkalPaymentSucceededQueue())
                .to(railwayExchange())
                .with(RK_PAYMENT_SUCCEEDED_TATKAL);
    }

    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("com.railwayBooking.*", "java.util.*", "java.lang.*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.warn("RabbitMQ broker NACK in TatkalService: correlation={}, cause={}", correlationData, cause);
            }
        });
        template.setReturnsCallback(returned -> log.warn(
                "RabbitMQ unrouted message in TatkalService: exchange={}, routingKey={}, replyText={}",
                returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));
        return template;
    }
}
