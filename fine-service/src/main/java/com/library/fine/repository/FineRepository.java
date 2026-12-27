package com.library.fine.repository;

import com.library.fine.entity.Fine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FineRepository extends JpaRepository<Fine, String> {
    Optional<Fine> findByLoanId(String loanId);

    boolean existsBySourceEventId(String sourceEventId);

    List<Fine> findByMemberIdOrderByCreatedAtDesc(String memberId);
}
