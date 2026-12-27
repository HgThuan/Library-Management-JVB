package com.library.catalog.dto;

import java.time.Instant;

public record BookResponse(
        String id,
        String isbn,
        String title,
        String publisher,
        Integer publishedYear,
        String description,
        String authorName,
        String categoryName,
        Instant createdAt,
        Instant updatedAt
) {
}
