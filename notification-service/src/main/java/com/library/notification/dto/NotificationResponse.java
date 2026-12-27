package com.library.notification.dto;

import com.library.notification.entity.Notification;

import java.time.Instant;

public record NotificationResponse(
        String id,
        String memberId,
        String loanId,
        Notification.Type type,
        String title,
        String message,
        boolean read,
        Instant createdAt
) {
}
