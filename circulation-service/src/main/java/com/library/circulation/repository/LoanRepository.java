package com.library.circulation.repository;

import com.library.circulation.entity.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LoanRepository extends JpaRepository<Loan, String> {
    Optional<Loan> findByIdempotencyKey(String idempotencyKey);

    List<Loan> findByMemberIdOrderByCreatedAtDesc(String memberId);

    List<Loan> findByStatusAndDueDateBefore(Loan.Status status, LocalDate date);

    List<Loan> findByStatusAndDueDateBetween(Loan.Status status, LocalDate start, LocalDate end);
}
