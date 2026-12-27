package com.library.inventory.dto;

public record AvailabilitySummaryResponse(
        String bookId,
        long totalCopies,
        long availableCopies
) {
}
