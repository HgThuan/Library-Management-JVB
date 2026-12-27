package com.library.circulation.event;

import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CirculationEventPublisher {
    private static final Logger log = LoggerFactory.getLogger(CirculationEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public void publish(String routingKey, CirculationEvent event) {
        try {
            rabbitTemplate.convertAndSend(EventConstants.EXCHANGE_LIBRARY_EVENTS, routingKey, event);
            log.info("Published event type={} eventId={} loanId={} routingKey={}",
                    event.eventType(), event.eventId(), event.loanId(), routingKey);
        } catch (Exception ex) {
            log.error("Failed to publish event type={} eventId={} loanId={}: {}",
                    event.eventType(), event.eventId(), event.loanId(), ex.getMessage());
        }
    }
}
