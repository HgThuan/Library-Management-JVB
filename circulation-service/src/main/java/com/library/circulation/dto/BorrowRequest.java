package com.library.circulation.dto;

import jakarta.validation.constraints.NotBlank;

import java.time.LocalDate;

public record BorrowRequest(
        @NotBlank(message = "Member ID is required")
        String memberId,
        @NotBlank(message = "Copy code is required")
        String copyCode,
        Integer borrowDays,
        LocalDate borrowedDate,
        String notes
) {
}
