package com.library.circulation.controller;

import com.library.circulation.dto.BorrowRequest;
import com.library.circulation.dto.DueScanResponse;
import com.library.circulation.dto.LoanResponse;
import com.library.circulation.dto.RenewRequest;
import com.library.circulation.dto.ReturnRequest;
import com.library.circulation.service.CirculationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/circulation")
@RequiredArgsConstructor
public class CirculationController {
    private final CirculationService circulationService;

    @PostMapping("/loans")
    public ResponseEntity<LoanResponse> borrowBook(
            @Valid @RequestBody BorrowRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(circulationService.borrow(request, idempotencyKey));
    }

    @GetMapping("/loans/{id}")
    public ResponseEntity<LoanResponse> getLoan(@PathVariable String id) {
        return ResponseEntity.ok(circulationService.getLoan(id));
    }

    @GetMapping("/members/{memberId}/loans")
    public ResponseEntity<List<LoanResponse>> getLoansByMember(@PathVariable String memberId) {
        return ResponseEntity.ok(circulationService.getLoansByMember(memberId));
    }

    @PostMapping("/loans/{id}/renew")
    public ResponseEntity<LoanResponse> renewLoan(
            @PathVariable String id,
            @RequestBody(required = false) RenewRequest request
    ) {
        return ResponseEntity.ok(circulationService.renew(id, request));
    }

    @PostMapping("/loans/{id}/return")
    public ResponseEntity<LoanResponse> returnLoan(
            @PathVariable String id,
            @RequestBody(required = false) ReturnRequest request
    ) {
        return ResponseEntity.ok(circulationService.returnLoan(id, request));
    }

    @PostMapping("/loans/scan-due")
    public ResponseEntity<DueScanResponse> scanDueLoans(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate referenceDate
    ) {
        return ResponseEntity.ok(circulationService.scanDueLoans(referenceDate));
    }
}
