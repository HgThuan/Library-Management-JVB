package com.library.fine.dto;

import com.library.fine.entity.Fine;

import java.math.BigDecimal;
import java.time.Instant;

public record FineResponse(
        String id,
        String loanId,
        String memberId,
        long overdueDays,
        BigDecimal dailyRate,
        BigDecimal amount,
        Fine.Status status,
        Instant createdAt,
        Instant updatedAt
) {
}
