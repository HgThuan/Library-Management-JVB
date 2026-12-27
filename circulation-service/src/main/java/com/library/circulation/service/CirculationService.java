package com.library.circulation.service;

import com.library.circulation.client.LibraryClients;
import com.library.circulation.dto.BorrowRequest;
import com.library.circulation.dto.DueScanResponse;
import com.library.circulation.dto.LoanResponse;
import com.library.circulation.dto.RenewRequest;
import com.library.circulation.dto.ReturnRequest;
import com.library.circulation.entity.Loan;
import com.library.circulation.event.CirculationEventPublisher;
import com.library.circulation.repository.LoanRepository;
import com.library.common.correlation.CorrelationIdConstants;
import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import com.library.common.exception.BusinessRuleException;
import com.library.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class CirculationService {
    private static final Logger log = LoggerFactory.getLogger(CirculationService.class);

    private final LoanRepository loanRepository;
    private final LibraryClients libraryClients;
    private final CirculationEventPublisher eventPublisher;
    private final int defaultBorrowDays;
    private final int defaultRenewDays;
    private final int maxRenewals;
    private final int dueSoonDays;
    private final boolean schedulingEnabled;

    public CirculationService(
            LoanRepository loanRepository,
            LibraryClients libraryClients,
            CirculationEventPublisher eventPublisher,
            @Value("${app.circulation.default-borrow-days:14}") int defaultBorrowDays,
            @Value("${app.circulation.default-renew-days:7}") int defaultRenewDays,
            @Value("${app.circulation.max-renewals:2}") int maxRenewals,
            @Value("${app.circulation.due-soon-days:2}") int dueSoonDays,
            @Value("${app.circulation.scheduling-enabled:true}") boolean schedulingEnabled
    ) {
        this.loanRepository = loanRepository;
        this.libraryClients = libraryClients;
        this.eventPublisher = eventPublisher;
        this.defaultBorrowDays = defaultBorrowDays;
        this.defaultRenewDays = defaultRenewDays;
        this.maxRenewals = maxRenewals;
        this.dueSoonDays = dueSoonDays;
        this.schedulingEnabled = schedulingEnabled;
    }

    @Transactional
    public LoanResponse borrow(BorrowRequest request, String idempotencyKey) {
        String cleanKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        if (cleanKey != null) {
            var existing = loanRepository.findByIdempotencyKey(cleanKey);
            if (existing.isPresent()) {
                log.info("Idempotent borrow returned existing loanId={} key={}", existing.get().getId(), cleanKey);
                return toResponse(existing.get());
            }
        }

        LibraryClients.MemberSummary member = libraryClients.getMember(request.memberId().trim());
        if (member == null || !member.cardEligible()) {
            throw new BusinessRuleException("Member card is not active or has expired: " + request.memberId());
        }

        String copyCode = request.copyCode().trim();
        LibraryClients.CopySummary copy = libraryClients.getCopy(copyCode);
        if (copy == null) {
            throw new ResourceNotFoundException("Book copy not found: " + copyCode);
        }

        int days = (request.borrowDays() != null && request.borrowDays() > 0)
                ? Math.min(request.borrowDays(), 60)
                : defaultBorrowDays;
        LocalDate borrowedDate = request.borrowedDate() != null ? request.borrowedDate() : LocalDate.now();
        LocalDate dueDate = borrowedDate.plusDays(days);

        String loanId = UUID.randomUUID().toString();
        libraryClients.checkoutCopy(copyCode, loanId);

        Loan saved;
        try {
            saved = loanRepository.save(Loan.builder()
                    .id(loanId)
                    .memberId(member.id())
                    .bookId(copy.bookId())
                    .copyCode(copyCode)
                    .status(Loan.Status.BORROWED)
                    .borrowedDate(borrowedDate)
                    .dueDate(dueDate)
                    .overdueDays(0L)
                    .renewalCount(0)
                    .maxRenewals(maxRenewals)
                    .idempotencyKey(cleanKey)
                    .notes(request.notes())
                    .build());
        } catch (RuntimeException ex) {
            log.error("Loan persistence failed for loanId={}, compensating inventory release", loanId, ex);
            try {
                libraryClients.releaseCopy(copyCode, loanId);
            } catch (RuntimeException releaseEx) {
                log.error("Failed compensating release for copyCode={} loanId={}", copyCode, loanId, releaseEx);
            }
            throw ex;
        }

        eventPublisher.publish(
                EventConstants.ROUTING_CIRCULATION_BORROWED,
                buildEvent("LOAN_BORROWED", saved)
        );
        log.info("Loan borrowed loanId={} memberId={} copyCode={} dueDate={}",
                saved.getId(), saved.getMemberId(), saved.getCopyCode(), saved.getDueDate());
        return toResponse(saved);
    }

    @Transactional
    public LoanResponse renew(String loanId, RenewRequest request) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanId));

        if (loan.getStatus() != Loan.Status.BORROWED) {
            throw new BusinessRuleException("Only active BORROWED loans can be renewed; current status=" + loan.getStatus());
        }
        if (loan.getDueDate().isBefore(LocalDate.now())) {
            throw new BusinessRuleException("Overdue loans cannot be renewed");
        }
        if (loan.getRenewalCount() >= loan.getMaxRenewals()) {
            throw new BusinessRuleException("Maximum renewals (" + loan.getMaxRenewals() + ") reached");
        }

        int extraDays = (request != null && request.extraDays() != null && request.extraDays() > 0)
                ? Math.min(request.extraDays(), 14)
                : defaultRenewDays;

        loan.setDueDate(loan.getDueDate().plusDays(extraDays));
        loan.setRenewalCount(loan.getRenewalCount() + 1);
        if (request != null && request.notes() != null && !request.notes().isBlank()) {
            loan.setNotes(request.notes().trim());
        }

        Loan saved = loanRepository.save(loan);
        eventPublisher.publish(
                EventConstants.ROUTING_CIRCULATION_RENEWED,
                buildEvent("LOAN_RENEWED", saved)
        );
        log.info("Loan renewed loanId={} newDueDate={} renewalCount={}",
                saved.getId(), saved.getDueDate(), saved.getRenewalCount());
        return toResponse(saved);
    }

    @Transactional
    public LoanResponse returnLoan(String loanId, ReturnRequest request) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanId));

        if (loan.getStatus() == Loan.Status.RETURNED) {
            log.info("Idempotent return ignored for already returned loanId={}", loanId);
            return toResponse(loan);
        }

        LocalDate returnedDate = (request != null && request.returnedDate() != null)
                ? request.returnedDate()
                : LocalDate.now();
        if (returnedDate.isBefore(loan.getBorrowedDate())) {
            throw new BusinessRuleException("Return date cannot be before borrowed date");
        }

        long overdueDays = Math.max(0L, ChronoUnit.DAYS.between(loan.getDueDate(), returnedDate));

        libraryClients.releaseCopy(loan.getCopyCode(), loan.getId());

        loan.setStatus(Loan.Status.RETURNED);
        loan.setReturnedDate(returnedDate);
        loan.setOverdueDays(overdueDays);
        if (request != null && request.notes() != null && !request.notes().isBlank()) {
            loan.setNotes(request.notes().trim());
        }

        Loan saved = loanRepository.save(loan);
        eventPublisher.publish(
                EventConstants.ROUTING_CIRCULATION_RETURNED,
                buildEvent("LOAN_RETURNED", saved)
        );
        log.info("Loan returned loanId={} returnedDate={} overdueDays={}",
                saved.getId(), saved.getReturnedDate(), saved.getOverdueDays());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public LoanResponse getLoan(String loanId) {
        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanId));
        return toResponse(loan);
    }

    @Transactional(readOnly = true)
    public List<LoanResponse> getLoansByMember(String memberId) {
        return loanRepository.findByMemberIdOrderByCreatedAtDesc(memberId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Scheduled(cron = "${app.circulation.due-scan-cron:0 0 8 * * *}")
    public void scheduledDueScan() {
        if (!schedulingEnabled) {
            return;
        }
        scanDueLoans(LocalDate.now());
    }

    @Transactional
    public DueScanResponse scanDueLoans(LocalDate referenceDate) {
        LocalDate today = referenceDate != null ? referenceDate : LocalDate.now();
        List<Loan> overdueLoans = loanRepository.findByStatusAndDueDateBefore(Loan.Status.BORROWED, today);
        for (Loan loan : overdueLoans) {
            loan.setStatus(Loan.Status.OVERDUE);
            loan.setOverdueDays(Math.max(1L, ChronoUnit.DAYS.between(loan.getDueDate(), today)));
            Loan saved = loanRepository.save(loan);
            eventPublisher.publish(EventConstants.ROUTING_CIRCULATION_OVERDUE, buildEvent("LOAN_OVERDUE", saved));
        }

        List<Loan> dueSoonLoans = loanRepository.findByStatusAndDueDateBetween(
                Loan.Status.BORROWED,
                today,
                today.plusDays(dueSoonDays)
        );
        for (Loan loan : dueSoonLoans) {
            eventPublisher.publish(EventConstants.ROUTING_CIRCULATION_DUE_SOON, buildEvent("LOAN_DUE_SOON", loan));
        }

        log.info("Due scan complete date={} markedOverdue={} dueSoonNotified={}",
                today, overdueLoans.size(), dueSoonLoans.size());
        return new DueScanResponse(overdueLoans.size(), dueSoonLoans.size());
    }

    private CirculationEvent buildEvent(String eventType, Loan loan) {
        String correlationId = MDC.get(CorrelationIdConstants.MDC_KEY);
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        return new CirculationEvent(
                UUID.randomUUID().toString(),
                eventType,
                correlationId,
                loan.getId(),
                loan.getMemberId(),
                loan.getBookId(),
                loan.getCopyCode(),
                loan.getDueDate(),
                loan.getReturnedDate(),
                loan.getOverdueDays(),
                Instant.now()
        );
    }

    private LoanResponse toResponse(Loan loan) {
        return new LoanResponse(
                loan.getId(),
                loan.getMemberId(),
                loan.getBookId(),
                loan.getCopyCode(),
                loan.getStatus(),
                loan.getBorrowedDate(),
                loan.getDueDate(),
                loan.getReturnedDate(),
                loan.getOverdueDays(),
                loan.getRenewalCount(),
                loan.getMaxRenewals(),
                loan.getNotes(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }
}
