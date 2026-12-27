package com.library.inventory.service;

import com.library.common.exception.ConflictException;
import com.library.common.exception.ResourceNotFoundException;
import com.library.inventory.dto.AvailabilitySummaryResponse;
import com.library.inventory.dto.BookCopyResponse;
import com.library.inventory.dto.CreateCopyRequest;
import com.library.inventory.entity.BookCopy;
import com.library.inventory.repository.BookCopyRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class InventoryService {
    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final BookCopyRepository bookCopyRepository;

    @Transactional
    public BookCopyResponse createCopy(CreateCopyRequest request) {
        String code = request.copyCode().trim();
        if (bookCopyRepository.existsById(code)) {
            throw new ConflictException("Copy code already exists: " + code);
        }

        BookCopy saved = bookCopyRepository.save(BookCopy.builder()
                .copyCode(code)
                .bookId(request.bookId().trim())
                .location(request.location().trim())
                .status(BookCopy.Status.AVAILABLE)
                .build());

        log.info("Created copy copyCode={} bookId={}", saved.getCopyCode(), saved.getBookId());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public BookCopyResponse getCopy(String copyCode) {
        BookCopy copy = bookCopyRepository.findById(copyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Book copy not found: " + copyCode));
        return toResponse(copy);
    }

    @Transactional(readOnly = true)
    public List<BookCopyResponse> getCopiesByBook(String bookId) {
        return bookCopyRepository.findByBookIdOrderByCopyCodeAsc(bookId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public AvailabilitySummaryResponse getAvailabilitySummary(String bookId) {
        long total = bookCopyRepository.countByBookId(bookId);
        long available = bookCopyRepository.countByBookIdAndStatus(bookId, BookCopy.Status.AVAILABLE);
        return new AvailabilitySummaryResponse(bookId, total, available);
    }

    @Transactional
    public BookCopyResponse checkoutCopy(String copyCode, String loanId) {
        BookCopy existing = bookCopyRepository.findById(copyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Book copy not found: " + copyCode));

        // Idempotent retry for the same loan
        if (existing.getStatus() == BookCopy.Status.BORROWED && loanId.equals(existing.getHeldByLoanId())) {
            log.info("Idempotent checkout ignored for copyCode={} loanId={}", copyCode, loanId);
            return toResponse(existing);
        }

        int updated = bookCopyRepository.atomicCheckout(copyCode, loanId, Instant.now());
        if (updated == 0) {
            throw new ConflictException("Book copy " + copyCode + " is not available for borrowing");
        }

        BookCopy after = bookCopyRepository.findById(copyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Book copy not found: " + copyCode));
        log.info("Checked out copyCode={} loanId={}", copyCode, loanId);
        return toResponse(after);
    }

    @Transactional
    public BookCopyResponse releaseCopy(String copyCode, String loanId) {
        BookCopy existing = bookCopyRepository.findById(copyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Book copy not found: " + copyCode));

        // Idempotent retry when already released
        if (existing.getStatus() == BookCopy.Status.AVAILABLE && existing.getHeldByLoanId() == null) {
            log.info("Idempotent release ignored for copyCode={} loanId={}", copyCode, loanId);
            return toResponse(existing);
        }

        int updated = bookCopyRepository.atomicRelease(copyCode, loanId, Instant.now());
        if (updated == 0) {
            throw new ConflictException("Book copy " + copyCode + " cannot be released by loan " + loanId);
        }

        BookCopy after = bookCopyRepository.findById(copyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Book copy not found: " + copyCode));
        log.info("Released copyCode={} loanId={}", copyCode, loanId);
        return toResponse(after);
    }

    @Transactional
    public BookCopyResponse updateStatus(String copyCode, BookCopy.Status status) {
        BookCopy copy = bookCopyRepository.findById(copyCode)
                .orElseThrow(() -> new ResourceNotFoundException("Book copy not found: " + copyCode));
        if (status == BookCopy.Status.AVAILABLE) {
            copy.setHeldByLoanId(null);
        }
        copy.setStatus(status);
        BookCopy saved = bookCopyRepository.save(copy);
        log.info("Updated copy status copyCode={} status={}", copyCode, status);
        return toResponse(saved);
    }

    private BookCopyResponse toResponse(BookCopy copy) {
        return new BookCopyResponse(
                copy.getCopyCode(),
                copy.getBookId(),
                copy.getLocation(),
                copy.getStatus(),
                copy.getHeldByLoanId(),
                copy.getVersion(),
                copy.getUpdatedAt()
        );
    }
}
