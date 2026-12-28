package com.library.fine;

import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import com.library.common.event.FineCreatedEvent;
import com.library.fine.dto.FineResponse;
import com.library.fine.entity.Fine;
import com.library.fine.repository.FineRepository;
import com.library.fine.service.FineService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FineServiceTest {
    @Mock
    private FineRepository fineRepository;
    @Mock
    private RabbitTemplate rabbitTemplate;

    private FineService fineService;

    @BeforeEach
    void setUp() {
        fineService = new FineService(fineRepository, rabbitTemplate, new BigDecimal("5000"), new BigDecimal("200000"));
    }

    @Test
    void calculateAmount_appliesDailyRateAndCap() {
        assertThat(fineService.calculateAmount(0)).isEqualByComparingTo("0");
        assertThat(fineService.calculateAmount(4)).isEqualByComparingTo("20000");
        assertThat(fineService.calculateAmount(100)).isEqualByComparingTo("200000");
    }

    @Test
    void processCirculationEvent_overdueReturn_createsPendingFineAndPublishesEvent() {
        CirculationEvent event = new CirculationEvent(
                "evt-1", "LOAN_RETURNED", "corr-1", "loan-1", "m1", "b1", "COPY-1",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 6), 5L, Instant.now()
        );
        when(fineRepository.existsBySourceEventId("evt-1")).thenReturn(false);
        when(fineRepository.findByLoanId("loan-1")).thenReturn(Optional.empty());
        when(fineRepository.save(any(Fine.class))).thenAnswer(inv -> {
            Fine f = inv.getArgument(0);
            f.setId("fine-1");
            return f;
        });

        Optional<FineResponse> result = fineService.processCirculationEvent(event);

        assertThat(result).isPresent();
        assertThat(result.get().amount()).isEqualByComparingTo("25000");
        assertThat(result.get().status()).isEqualTo(Fine.Status.PENDING);
        verify(rabbitTemplate).convertAndSend(
                eq(EventConstants.EXCHANGE_LIBRARY_EVENTS),
                eq(EventConstants.ROUTING_FINE_CREATED),
                any(FineCreatedEvent.class)
        );
    }

    @Test
    void processCirculationEvent_duplicateEvent_isIdempotent() {
        CirculationEvent event = new CirculationEvent(
                "evt-dup", "LOAN_RETURNED", "corr-1", "loan-1", "m1", "b1", "COPY-1",
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 4), 3L, Instant.now()
        );
        Fine existing = Fine.builder()
                .id("fine-1").loanId("loan-1").memberId("m1").overdueDays(3)
                .dailyRate(new BigDecimal("5000")).amount(new BigDecimal("15000"))
                .status(Fine.Status.PENDING).build();
        when(fineRepository.existsBySourceEventId("evt-dup")).thenReturn(true);
        when(fineRepository.findByLoanId("loan-1")).thenReturn(Optional.of(existing));

        Optional<FineResponse> result = fineService.processCirculationEvent(event);

        assertThat(result).isPresent();
        verify(fineRepository, never()).save(any());
    }
}
