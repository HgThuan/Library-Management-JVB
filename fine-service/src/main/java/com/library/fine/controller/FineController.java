package com.library.fine.controller;

import com.library.fine.dto.FineResponse;
import com.library.fine.service.FineService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/fines")
@RequiredArgsConstructor
public class FineController {
    private final FineService fineService;

    @GetMapping("/{id}")
    public ResponseEntity<FineResponse> getFine(@PathVariable String id) {
        return ResponseEntity.ok(fineService.getFineById(id));
    }

    @GetMapping("/loans/{loanId}")
    public ResponseEntity<FineResponse> getFineByLoan(@PathVariable String loanId) {
        return ResponseEntity.ok(fineService.getFineByLoan(loanId));
    }

    @GetMapping("/members/{memberId}")
    public ResponseEntity<List<FineResponse>> getFinesByMember(@PathVariable String memberId) {
        return ResponseEntity.ok(fineService.getFinesByMember(memberId));
    }

    @PostMapping("/{id}/pay")
    public ResponseEntity<FineResponse> payFine(@PathVariable String id) {
        return ResponseEntity.ok(fineService.payFine(id));
    }

    @PostMapping("/{id}/waive")
    public ResponseEntity<FineResponse> waiveFine(@PathVariable String id) {
        return ResponseEntity.ok(fineService.waiveFine(id));
    }

    @Getmapping("/test")
        public String<> test(){
             return ResponseEntity.ok("Hello World");
        }
       

}
