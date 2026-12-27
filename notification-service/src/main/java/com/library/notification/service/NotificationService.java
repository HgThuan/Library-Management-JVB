package com.library.notification.service;

import com.library.common.event.CirculationEvent;
import com.library.common.event.FineCreatedEvent;
import com.library.common.exception.ResourceNotFoundException;
import com.library.notification.dto.NotificationResponse;
import com.library.notification.entity.Notification;
import com.library.notification.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;

    @Transactional
    public void recordCirculationNotification(CirculationEvent event) {
        if (event.eventId() != null && notificationRepository.existsBySourceEventId(event.eventId())) {
            log.info("Duplicate notification event ignored eventId={}", event.eventId());
            return;
        }

        Notification.Type type;
        String title;
        String message;

        switch (event.eventType()) {
            case "LOAN_BORROWED" -> {
                type = Notification.Type.BORROWED;
                title = "Book borrowed successfully";
                message = "Copy " + event.copyCode() + " borrowed. Due date: " + event.dueDate();
            }
            case "LOAN_RENEWED" -> {
                type = Notification.Type.RENEWED;
                title = "Loan renewed";
                message = "Copy " + event.copyCode() + " renewed. New due date: " + event.dueDate();
            }
            case "LOAN_RETURNED" -> {
                type = Notification.Type.RETURNED;
                title = "Book returned";
                message = event.overdueDays() > 0
                        ? "Copy " + event.copyCode() + " returned " + event.overdueDays() + " day(s) late."
                        : "Copy " + event.copyCode() + " returned on time.";
            }
            case "LOAN_DUE_SOON" -> {
                type = Notification.Type.DUE_SOON;
                title = "Loan due soon";
                message = "Copy " + event.copyCode() + " is due on " + event.dueDate() + ".";
            }
            case "LOAN_OVERDUE" -> {
                type = Notification.Type.OVERDUE;
                title = "Loan overdue";
                message = "Copy " + event.copyCode() + " is overdue by " + event.overdueDays() + " day(s).";
            }
            default -> {
                log.warn("Ignoring unknown circulation eventType={}", event.eventType());
                return;
            }
        }

        Notification saved = notificationRepository.save(Notification.builder()
                .memberId(event.memberId())
                .loanId(event.loanId())
                .type(type)
                .title(title)
                .message(message)
                .read(false)
                .sourceEventId(event.eventId())
                .build());

        log.info("Stored notification id={} type={} memberId={} loanId={}",
                saved.getId(), saved.getType(), saved.getMemberId(), saved.getLoanId());
    }

    @Transactional
    public void recordFineNotification(FineCreatedEvent event) {
        if (event.eventId() != null && notificationRepository.existsBySourceEventId(event.eventId())) {
            log.info("Duplicate fine notification ignored eventId={}", event.eventId());
            return;
        }

        Notification saved = notificationRepository.save(Notification.builder()
                .memberId(event.memberId())
                .loanId(event.loanId())
                .type(Notification.Type.FINE_CREATED)
                .title("Overdue fine generated")
                .message("Fine of " + event.amount() + " (" + event.status() + ") for "
                        + event.overdueDays() + " overdue day(s).")
                .read(false)
                .sourceEventId(event.eventId())
                .build());

        log.info("Stored fine notification id={} memberId={} loanId={} amount={}",
                saved.getId(), saved.getMemberId(), saved.getLoanId(), event.amount());
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getByMember(String memberId) {
        return notificationRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public NotificationResponse markAsRead(String id) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + id));
        notification.setRead(true);
        return toResponse(notificationRepository.save(notification));
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getMemberId(),
                notification.getLoanId(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.isRead(),
                notification.getCreatedAt()
        );
    }
}
