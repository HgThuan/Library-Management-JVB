package com.library.common.event;

import java.math.BigDecimal;
import java.time.Instant;

public record FineCreatedEvent(
        String eventId,
        String correlationId,
        String fineId,
        String loanId,
        String memberId,
        long overdueDays,
        BigDecimal amount,
        String status,
        Instant occurredAt
) {
}
