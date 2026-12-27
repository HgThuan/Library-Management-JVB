package com.library.common.event;

import java.time.Instant;
import java.time.LocalDate;

public record CirculationEvent(
        String eventId,
        String eventType,
        String correlationId,
        String loanId,
        String memberId,
        String bookId,
        String copyCode,
        LocalDate dueDate,
        LocalDate returnedDate,
        long overdueDays,
        Instant occurredAt
) {
}
