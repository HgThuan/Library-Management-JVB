package com.library.circulation.dto;

import java.time.LocalDate;

public record ReturnRequest(
        LocalDate returnedDate,
        String notes
) {
}
