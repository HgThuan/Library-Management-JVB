package com.library.fine.event;

import com.library.common.correlation.CorrelationIdConstants;
import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import com.library.fine.service.FineService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class FineEventListener {
    private static final Logger log = LoggerFactory.getLogger(FineEventListener.class);

    private final FineService fineService;

    @RabbitListener(queues = EventConstants.QUEUE_FINE_CIRCULATION)
    public void handleCirculationEvent(CirculationEvent event) {
        if (event.correlationId() != null && !event.correlationId().isBlank()) {
            MDC.put(CorrelationIdConstants.MDC_KEY, event.correlationId());
        }
        try {
            log.info("Received circulation event type={} loanId={} overdueDays={}",
                    event.eventType(), event.loanId(), event.overdueDays());
            fineService.processCirculationEvent(event);
        } finally {
            MDC.remove(CorrelationIdConstants.MDC_KEY);
        }
    }
}
