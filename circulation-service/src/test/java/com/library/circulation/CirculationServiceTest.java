package com.library.circulation;

import com.library.circulation.client.LibraryClients;
import com.library.circulation.dto.BorrowRequest;
import com.library.circulation.dto.LoanResponse;
import com.library.circulation.dto.RenewRequest;
import com.library.circulation.dto.ReturnRequest;
import com.library.circulation.entity.Loan;
import com.library.circulation.event.CirculationEventPublisher;
import com.library.circulation.repository.LoanRepository;
import com.library.circulation.service.CirculationService;
import com.library.common.event.CirculationEvent;
import com.library.common.event.EventConstants;
import com.library.common.exception.BusinessRuleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CirculationServiceTest {
    @Mock
    private LoanRepository loanRepository;
    @Mock
    private LibraryClients libraryClients;
    @Mock
    private CirculationEventPublisher eventPublisher;

    private CirculationService circulationService;

    @BeforeEach
    void setUp() {
        circulationService = new CirculationService(loanRepository, libraryClients, eventPublisher, 14, 7, 2, 2, false);
    }

    @Test
    void borrow_validMemberAndCopy_persistsLoanAndPublishesEvent() {
        BorrowRequest req = new BorrowRequest("m1", "COPY-1", 10, LocalDate.of(2026, 12, 1), "note");
        when(loanRepository.findByIdempotencyKey("idem-1")).thenReturn(Optional.empty());
        when(libraryClients.getMember("m1")).thenReturn(new LibraryClients.MemberSummary("m1", "Alice", "ACTIVE", true));
        when(libraryClients.getCopy("COPY-1")).thenReturn(new LibraryClients.CopySummary("COPY-1", "b1", "AVAILABLE", null));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse res = circulationService.borrow(req, "idem-1");

        assertThat(res.status()).isEqualTo(Loan.Status.BORROWED);
        assertThat(res.dueDate()).isEqualTo(LocalDate.of(2026, 12, 11));
        verify(libraryClients).checkoutCopy(eq("COPY-1"), eq(res.id()));
        verify(eventPublisher).publish(eq(EventConstants.ROUTING_CIRCULATION_BORROWED), any(CirculationEvent.class));
    }

    @Test
    void borrow_duplicateIdempotencyKey_returnsExistingLoanWithoutSideEffects() {
        Loan existing = Loan.builder()
                .id("loan-existing")
                .memberId("m1")
                .bookId("b1")
                .copyCode("COPY-1")
                .status(Loan.Status.BORROWED)
                .borrowedDate(LocalDate.now())
                .dueDate(LocalDate.now().plusDays(14))
                .build();
        when(loanRepository.findByIdempotencyKey("idem-dup")).thenReturn(Optional.of(existing));

        LoanResponse res = circulationService.borrow(new BorrowRequest("m1", "COPY-1", 14, null, null), "idem-dup");

        assertThat(res.id()).isEqualTo("loan-existing");
        verify(libraryClients, never()).checkoutCopy(any(), any());
        verify(eventPublisher, never()).publish(any(), any());
    }

    @Test
    void borrow_inactiveCard_throwsBusinessRuleException() {
        when(libraryClients.getMember("m2")).thenReturn(new LibraryClients.MemberSummary("m2", "Bob", "SUSPENDED", false));

        assertThatThrownBy(() -> circulationService.borrow(new BorrowRequest("m2", "COPY-1", 14, null, null), null))
                .isInstanceOf(BusinessRuleException.class);
        verify(libraryClients, never()).checkoutCopy(any(), any());
    }

    @Test
    void returnLoan_lateReturn_calculatesOverdueDaysAndPublishesEvent() {
        Loan loan = Loan.builder()
                .id("loan-1")
                .memberId("m1")
                .bookId("b1")
                .copyCode("COPY-1")
                .status(Loan.Status.BORROWED)
                .borrowedDate(LocalDate.of(2026, 12, 1))
                .dueDate(LocalDate.of(2026, 12, 10))
                .build();
        when(loanRepository.findById("loan-1")).thenReturn(Optional.of(loan));
        when(loanRepository.save(any(Loan.class))).thenAnswer(inv -> inv.getArgument(0));

        LoanResponse res = circulationService.returnLoan("loan-1", new ReturnRequest(LocalDate.of(2026, 12, 15), "late"));

        assertThat(res.status()).isEqualTo(Loan.Status.RETURNED);
        assertThat(res.overdueDays()).isEqualTo(5L);
        assertThat(res.notes()).isEqualTo("late");
        verify(libraryClients).releaseCopy("COPY-1", "loan-1");

        ArgumentCaptor<CirculationEvent> captor = ArgumentCaptor.forClass(CirculationEvent.class);
        verify(eventPublisher).publish(eq(EventConstants.ROUTING_CIRCULATION_RETURNED), captor.capture());
        assertThat(captor.getValue().overdueDays()).isEqualTo(5L);
    }

    @Test
    void renew_exceedsMaxRenewals_throwsBusinessRuleException() {
        Loan loan = Loan.builder()
                .id("loan-1")
                .status(Loan.Status.BORROWED)
                .dueDate(LocalDate.now().plusDays(5))
                .renewalCount(2)
                .maxRenewals(2)
                .build();
        when(loanRepository.findById("loan-1")).thenReturn(Optional.of(loan));

        assertThatThrownBy(() -> circulationService.renew("loan-1", new RenewRequest(7, null)))
                .isInstanceOf(BusinessRuleException.class);
    }
}
