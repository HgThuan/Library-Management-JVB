package com.library.circulation.dto;

public record RenewRequest(
        Integer extraDays,
        String notes
) {
}
