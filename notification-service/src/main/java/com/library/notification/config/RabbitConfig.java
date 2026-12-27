package com.library.notification.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.library.common.event.EventConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    @Bean
    public TopicExchange libraryEventsExchange() {
        return new TopicExchange(EventConstants.EXCHANGE_LIBRARY_EVENTS, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(EventConstants.EXCHANGE_DLX, true, false);
    }

    @Bean
    public Queue notificationEventsQueue() {
        return QueueBuilder.durable(EventConstants.QUEUE_NOTIFICATION_EVENTS)
                .withArgument("x-dead-letter-exchange", EventConstants.EXCHANGE_DLX)
                .withArgument("x-dead-letter-routing-key", EventConstants.QUEUE_DEAD_LETTER)
                .build();
    }

    @Bean
    public Binding notificationCirculationBinding(Queue notificationEventsQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder.bind(notificationEventsQueue)
                .to(libraryEventsExchange)
                .with("circulation.*");
    }

    @Bean
    public Binding notificationFineBinding(Queue notificationEventsQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder.bind(notificationEventsQueue)
                .to(libraryEventsExchange)
                .with(EventConstants.ROUTING_FINE_CREATED);
    }

    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
