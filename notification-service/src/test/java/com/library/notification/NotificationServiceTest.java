package com.library.notification;

import com.library.common.event.CirculationEvent;
import com.library.common.event.FineCreatedEvent;
import com.library.notification.entity.Notification;
import com.library.notification.repository.NotificationRepository;
import com.library.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock
    private NotificationRepository notificationRepository;
    @InjectMocks
    private NotificationService notificationService;

    @Test
    void recordCirculationNotification_savesDueSoonNotification() {
        CirculationEvent event = new CirculationEvent(
                "evt-10", "LOAN_DUE_SOON", "corr-10", "loan-10", "m10", "b10", "COPY-10",
                LocalDate.of(2026, 12, 30), null, 0L, Instant.now()
        );
        when(notificationRepository.existsBySourceEventId("evt-10")).thenReturn(false);
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));

        notificationService.recordCirculationNotification(event);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        assertThat(captor.getValue().getType()).isEqualTo(Notification.Type.DUE_SOON);
        assertThat(captor.getValue().getMemberId()).isEqualTo("m10");
    }

    @Test
    void recordFineNotification_duplicateEvent_isIgnored() {
        FineCreatedEvent event = new FineCreatedEvent(
                "evt-fine-dup", "corr-1", "f1", "loan-1", "m1", 3L,
                new BigDecimal("15000"), "PENDING", Instant.now()
        );
        when(notificationRepository.existsBySourceEventId("evt-fine-dup")).thenReturn(true);

        notificationService.recordFineNotification(event);

        verify(notificationRepository, never()).save(any());
    }
}
