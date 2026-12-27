package com.library.fine.service;

import com.library.common.correlation.CorrelationIdConstants;
import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import com.library.common.event.FineCreatedEvent;
import com.library.common.exception.BusinessRuleException;
import com.library.common.exception.ResourceNotFoundException;
import com.library.fine.dto.FineResponse;
import com.library.fine.entity.Fine;
import com.library.fine.repository.FineRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class FineService {
    private static final Logger log = LoggerFactory.getLogger(FineService.class);

    private final FineRepository fineRepository;
    private final RabbitTemplate rabbitTemplate;
    private final BigDecimal dailyRate;
    private final BigDecimal maxCap;

    public FineService(
            FineRepository fineRepository,
            RabbitTemplate rabbitTemplate,
            @Value("${app.fine.daily-rate:5000}") BigDecimal dailyRate,
            @Value("${app.fine.max-cap:200000}") BigDecimal maxCap
    ) {
        this.fineRepository = fineRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.dailyRate = dailyRate;
        this.maxCap = maxCap;
    }

    public BigDecimal calculateAmount(long overdueDays) {
        if (overdueDays <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal computed = dailyRate.multiply(BigDecimal.valueOf(overdueDays));
        return computed.compareTo(maxCap) > 0 ? maxCap : computed;
    }

    @Transactional
    public Optional<FineResponse> processCirculationEvent(CirculationEvent event) {
        if (event.overdueDays() <= 0) {
            log.info("No fine needed for loanId={} eventType={} overdueDays={}",
                    event.loanId(), event.eventType(), event.overdueDays());
            return Optional.empty();
        }
        if (event.eventId() != null && fineRepository.existsBySourceEventId(event.eventId())) {
            log.info("Duplicate event ignored eventId={} loanId={}", event.eventId(), event.loanId());
            return fineRepository.findByLoanId(event.loanId()).map(this::toResponse);
        }

        Fine.Status targetStatus = "LOAN_RETURNED".equals(event.eventType())
                ? Fine.Status.PENDING
                : Fine.Status.ESTIMATED;

        BigDecimal amount = calculateAmount(event.overdueDays());

        Optional<Fine> existingOpt = fineRepository.findByLoanId(event.loanId());
        Fine fine;
        if (existingOpt.isPresent()) {
            fine = existingOpt.get();
            if (fine.getStatus() == Fine.Status.PAID || fine.getStatus() == Fine.Status.WAIVED) {
                log.info("Fine already settled for loanId={} status={}", event.loanId(), fine.getStatus());
                return Optional.of(toResponse(fine));
            }
            fine.setOverdueDays(event.overdueDays());
            fine.setDailyRate(dailyRate);
            fine.setAmount(amount);
            fine.setStatus(targetStatus);
            fine.setSourceEventId(event.eventId());
        } else {
            fine = Fine.builder()
                    .loanId(event.loanId())
                    .memberId(event.memberId())
                    .overdueDays(event.overdueDays())
                    .dailyRate(dailyRate)
                    .amount(amount)
                    .status(targetStatus)
                    .sourceEventId(event.eventId())
                    .build();
        }

        Fine saved = fineRepository.save(fine);
        publishFineCreated(saved, event.correlationId());
        log.info("Processed fine id={} loanId={} overdueDays={} amount={} status={}",
                saved.getId(), saved.getLoanId(), saved.getOverdueDays(), saved.getAmount(), saved.getStatus());
        return Optional.of(toResponse(saved));
    }

    @Transactional(readOnly = true)
    public FineResponse getFineById(String id) {
        return fineRepository.findById(id)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Fine not found: " + id));
    }

    @Transactional(readOnly = true)
    public FineResponse getFineByLoan(String loanId) {
        return fineRepository.findByLoanId(loanId)
                .map(this::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Fine not found for loan: " + loanId));
    }

    @Transactional(readOnly = true)
    public List<FineResponse> getFinesByMember(String memberId) {
        return fineRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public FineResponse payFine(String id) {
        Fine fine = fineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fine not found: " + id));
        if (fine.getStatus() == Fine.Status.PAID) {
            return toResponse(fine);
        }
        if (fine.getStatus() == Fine.Status.WAIVED) {
            throw new BusinessRuleException("Waived fine cannot be paid");
        }
        fine.setStatus(Fine.Status.PAID);
        Fine saved = fineRepository.save(fine);
        log.info("Fine paid id={} loanId={} amount={}", saved.getId(), saved.getLoanId(), saved.getAmount());
        return toResponse(saved);
    }

    @Transactional
    public FineResponse waiveFine(String id) {
        Fine fine = fineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Fine not found: " + id));
        if (fine.getStatus() == Fine.Status.PAID) {
            throw new BusinessRuleException("Paid fine cannot be waived");
        }
        fine.setStatus(Fine.Status.WAIVED);
        Fine saved = fineRepository.save(fine);
        log.info("Fine waived id={} loanId={}", saved.getId(), saved.getLoanId());
        return toResponse(saved);
    }

    private void publishFineCreated(Fine fine, String correlationId) {
        String effectiveCorr = (correlationId != null && !correlationId.isBlank())
                ? correlationId
                : MDC.get(CorrelationIdConstants.MDC_KEY);
        if (effectiveCorr == null || effectiveCorr.isBlank()) {
            effectiveCorr = UUID.randomUUID().toString();
        }
        FineCreatedEvent fineEvent = new FineCreatedEvent(
                UUID.randomUUID().toString(),
                effectiveCorr,
                fine.getId(),
                fine.getLoanId(),
                fine.getMemberId(),
                fine.getOverdueDays(),
                fine.getAmount(),
                fine.getStatus().name(),
                Instant.now()
        );
        try {
            rabbitTemplate.convertAndSend(EventConstants.EXCHANGE_LIBRARY_EVENTS, EventConstants.ROUTING_FINE_CREATED, fineEvent);
        } catch (Exception ex) {
            log.error("Failed to publish fine.created event for fineId={}: {}", fine.getId(), ex.getMessage());
        }
    }

    private FineResponse toResponse(Fine fine) {
        return new FineResponse(
                fine.getId(),
                fine.getLoanId(),
                fine.getMemberId(),
                fine.getOverdueDays(),
                fine.getDailyRate(),
                fine.getAmount(),
                fine.getStatus(),
                fine.getCreatedAt(),
                fine.getUpdatedAt()
        );
    }
}
