package com.library.circulation.dto;

public record DueScanResponse(
        int markedOverdue,
        int dueSoonNotified
) {
}
