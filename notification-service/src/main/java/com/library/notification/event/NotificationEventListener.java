package com.library.notification.event;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.library.common.correlation.CorrelationIdConstants;
import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import com.library.common.event.FineCreatedEvent;
import com.library.notification.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@RequiredArgsConstructor
public class NotificationEventListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    @RabbitListener(queues = EventConstants.QUEUE_NOTIFICATION_EVENTS)
    public void onMessage(Message message) throws IOException {
        String routingKey = message.getMessageProperties().getReceivedRoutingKey();
        if (EventConstants.ROUTING_FINE_CREATED.equals(routingKey)) {
            FineCreatedEvent fineEvent = objectMapper.readValue(message.getBody(), FineCreatedEvent.class);
            runWithCorrelation(fineEvent.correlationId(), () -> {
                log.info("Received fine.created event fineId={} loanId={}", fineEvent.fineId(), fineEvent.loanId());
                notificationService.recordFineNotification(fineEvent);
            });
        } else {
            CirculationEvent circulationEvent = objectMapper.readValue(message.getBody(), CirculationEvent.class);
            runWithCorrelation(circulationEvent.correlationId(), () -> {
                log.info("Received circulation event type={} loanId={}", circulationEvent.eventType(), circulationEvent.loanId());
                notificationService.recordCirculationNotification(circulationEvent);
            });
        }
    }

    private void runWithCorrelation(String correlationId, Runnable action) {
        if (correlationId != null && !correlationId.isBlank()) {
            MDC.put(CorrelationIdConstants.MDC_KEY, correlationId);
        }
        try {
            action.run();
        } finally {
            MDC.remove(CorrelationIdConstants.MDC_KEY);
        }
    }
}
