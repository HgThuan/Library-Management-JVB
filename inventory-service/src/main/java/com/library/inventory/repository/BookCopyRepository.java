package com.library.inventory.repository;

import com.library.inventory.entity.BookCopy;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface BookCopyRepository extends JpaRepository<BookCopy, String> {
    List<BookCopy> findByBookIdOrderByCopyCodeAsc(String bookId);

    long countByBookId(String bookId);

    long countByBookIdAndStatus(String bookId, BookCopy.Status status);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE BookCopy c
            SET c.status = com.library.inventory.entity.BookCopy$Status.BORROWED,
                c.heldByLoanId = :loanId,
                c.version = c.version + 1,
                c.updatedAt = :now
            WHERE c.copyCode = :copyCode
              AND c.status = com.library.inventory.entity.BookCopy$Status.AVAILABLE
            """)
    int atomicCheckout(
            @Param("copyCode") String copyCode,
            @Param("loanId") String loanId,
            @Param("now") Instant now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE BookCopy c
            SET c.status = com.library.inventory.entity.BookCopy$Status.AVAILABLE,
                c.heldByLoanId = NULL,
                c.version = c.version + 1,
                c.updatedAt = :now
            WHERE c.copyCode = :copyCode
              AND c.status IN (
                  com.library.inventory.entity.BookCopy$Status.BORROWED,
                  com.library.inventory.entity.BookCopy$Status.RESERVED
              )
              AND (c.heldByLoanId = :loanId OR c.heldByLoanId IS NULL)
            """)
    int atomicRelease(
            @Param("copyCode") String copyCode,
            @Param("loanId") String loanId,
            @Param("now") Instant now
    );
}
