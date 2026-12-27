package com.library.circulation.dto;

import com.library.circulation.entity.Loan;

import java.time.Instant;
import java.time.LocalDate;

public record LoanResponse(
        String id,
        String memberId,
        String bookId,
        String copyCode,
        Loan.Status status,
        LocalDate borrowedDate,
        LocalDate dueDate,
        LocalDate returnedDate,
        long overdueDays,
        int renewalCount,
        int maxRenewals,
        String notes,
        Instant createdAt,
        Instant updatedAt
) {
}
