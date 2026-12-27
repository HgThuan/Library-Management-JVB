package com.library.inventory.controller;

import com.library.inventory.dto.AvailabilitySummaryResponse;
import com.library.inventory.dto.BookCopyResponse;
import com.library.inventory.dto.CreateCopyRequest;
import com.library.inventory.dto.LoanActionRequest;
import com.library.inventory.entity.BookCopy;
import com.library.inventory.service.InventoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/inventory")
@RequiredArgsConstructor
public class InventoryController {
    private final InventoryService inventoryService;

    @PostMapping("/copies")
    public ResponseEntity<BookCopyResponse> createCopy(@Valid @RequestBody CreateCopyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inventoryService.createCopy(request));
    }

    @GetMapping("/copies/{copyCode}")
    public ResponseEntity<BookCopyResponse> getCopy(@PathVariable String copyCode) {
        return ResponseEntity.ok(inventoryService.getCopy(copyCode));
    }

    @GetMapping("/books/{bookId}/copies")
    public ResponseEntity<List<BookCopyResponse>> getCopiesByBook(@PathVariable String bookId) {
        return ResponseEntity.ok(inventoryService.getCopiesByBook(bookId));
    }

    @GetMapping("/books/{bookId}/availability")
    public ResponseEntity<AvailabilitySummaryResponse> getAvailability(@PathVariable String bookId) {
        return ResponseEntity.ok(inventoryService.getAvailabilitySummary(bookId));
    }

    @PostMapping("/copies/{copyCode}/checkout")
    public ResponseEntity<BookCopyResponse> checkoutCopy(
            @PathVariable String copyCode,
            @Valid @RequestBody LoanActionRequest request
    ) {
        return ResponseEntity.ok(inventoryService.checkoutCopy(copyCode, request.loanId()));
    }

    @PostMapping("/copies/{copyCode}/release")
    public ResponseEntity<BookCopyResponse> releaseCopy(
            @PathVariable String copyCode,
            @Valid @RequestBody LoanActionRequest request
    ) {
        return ResponseEntity.ok(inventoryService.releaseCopy(copyCode, request.loanId()));
    }

    @PutMapping("/copies/{copyCode}/status")
    public ResponseEntity<BookCopyResponse> updateStatus(
            @PathVariable String copyCode,
            @RequestParam BookCopy.Status status
    ) {
        return ResponseEntity.ok(inventoryService.updateStatus(copyCode, status));
    }
}
