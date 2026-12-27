package com.library.inventory;

import com.library.common.exception.ConflictException;
import com.library.inventory.dto.BookCopyResponse;
import com.library.inventory.dto.CreateCopyRequest;
import com.library.inventory.entity.BookCopy;
import com.library.inventory.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class InventoryServiceIntegrationTest {
    @Autowired
    private InventoryService inventoryService;

    @Test
    void atomicCheckout_preventsDoubleBorrowAndSupportsIdempotentRetry() {
        inventoryService.createCopy(new CreateCopyRequest("COPY-001", "book-1", "Shelf-A1"));

        BookCopyResponse first = inventoryService.checkoutCopy("COPY-001", "loan-1");
        assertThat(first.status()).isEqualTo(BookCopy.Status.BORROWED);
        assertThat(first.heldByLoanId()).isEqualTo("loan-1");

        // Idempotent retry for the SAME loan succeeds
        BookCopyResponse retry = inventoryService.checkoutCopy("COPY-001", "loan-1");
        assertThat(retry.heldByLoanId()).isEqualTo("loan-1");

        // Another loan trying to borrow the SAME copy is rejected
        assertThatThrownBy(() -> inventoryService.checkoutCopy("COPY-001", "loan-2"))
                .isInstanceOf(ConflictException.class);

        // Wrong loan cannot release copy
        assertThatThrownBy(() -> inventoryService.releaseCopy("COPY-001", "loan-2"))
                .isInstanceOf(ConflictException.class);

        // Correct loan releases copy back to AVAILABLE
        BookCopyResponse released = inventoryService.releaseCopy("COPY-001", "loan-1");
        assertThat(released.status()).isEqualTo(BookCopy.Status.AVAILABLE);
        assertThat(released.heldByLoanId()).isNull();
        assertThat(inventoryService.getAvailabilitySummary("book-1").availableCopies()).isEqualTo(1L);
    }
}
