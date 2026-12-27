package com.library.inventory.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateCopyRequest(
        @NotBlank(message = "Copy code is required")
        String copyCode,
        @NotBlank(message = "Book ID is required")
        String bookId,
        @NotBlank(message = "Location is required")
        String location
) {
}
