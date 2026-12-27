package com.library.inventory.dto;

import com.library.inventory.entity.BookCopy;

import java.time.Instant;

public record BookCopyResponse(
        String copyCode,
        String bookId,
        String location,
        BookCopy.Status status,
        String heldByLoanId,
        Long version,
        Instant updatedAt
) {
}
