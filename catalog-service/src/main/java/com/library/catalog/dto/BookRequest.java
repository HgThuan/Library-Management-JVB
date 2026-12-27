package com.library.catalog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookRequest(
        @NotBlank(message = "ISBN is required")
        @Size(max = 32, message = "ISBN must be at most 32 characters")
        String isbn,
        @NotBlank(message = "Title is required")
        String title,
        String publisher,
        Integer publishedYear,
        String description,
        @NotBlank(message = "Author name is required")
        String authorName,
        @NotBlank(message = "Category name is required")
        String categoryName
) {
}
