package com.library.fine.config;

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
    public Queue fineCirculationQueue() {
        return QueueBuilder.durable(EventConstants.QUEUE_FINE_CIRCULATION)
                .withArgument("x-dead-letter-exchange", EventConstants.EXCHANGE_DLX)
                .withArgument("x-dead-letter-routing-key", EventConstants.QUEUE_DEAD_LETTER)
                .build();
    }

    @Bean
    public Binding fineReturnedBinding(Queue fineCirculationQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder.bind(fineCirculationQueue)
                .to(libraryEventsExchange)
                .with(EventConstants.ROUTING_CIRCULATION_RETURNED);
    }

    @Bean
    public Binding fineOverdueBinding(Queue fineCirculationQueue, TopicExchange libraryEventsExchange) {
        return BindingBuilder.bind(fineCirculationQueue)
                .to(libraryEventsExchange)
                .with(EventConstants.ROUTING_CIRCULATION_OVERDUE);
    }

    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
