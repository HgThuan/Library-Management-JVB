package com.library.inventory.dto;

import jakarta.validation.constraints.NotBlank;

public record LoanActionRequest(
        @NotBlank(message = "Loan ID is required")
        String loanId
) {
}
