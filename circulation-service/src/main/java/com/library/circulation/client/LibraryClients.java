package com.library.circulation.client;

import com.library.common.exception.BusinessRuleException;
import com.library.common.exception.ConflictException;
import com.library.common.exception.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.function.Supplier;

@Component
public class LibraryClients {
    private static final Logger log = LoggerFactory.getLogger(LibraryClients.class);

    private final RestClient memberClient;
    private final RestClient inventoryClient;
    private final int maxRetries;

    public LibraryClients(
            RestClient.Builder builder,
            @Value("${app.services.member-url}") String memberUrl,
            @Value("${app.services.inventory-url}") String inventoryUrl,
            @Value("${app.http.max-retries:2}") int maxRetries
    ) {
        this.memberClient = builder.baseUrl(memberUrl).build();
        this.inventoryClient = builder.baseUrl(inventoryUrl).build();
        this.maxRetries = maxRetries;
    }

    public MemberSummary getMember(String memberId) {
        return withRetry("member-service GET member", () -> {
            try {
                return memberClient.get()
                        .uri("/api/v1/members/{id}", memberId)
                        .retrieve()
                        .body(MemberSummary.class);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new ResourceNotFoundException("Member not found: " + memberId);
            }
        });
    }

    public CopySummary getCopy(String copyCode) {
        return withRetry("inventory-service GET copy", () -> {
            try {
                return inventoryClient.get()
                        .uri("/api/v1/inventory/copies/{copyCode}", copyCode)
                        .retrieve()
                        .body(CopySummary.class);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new ResourceNotFoundException("Book copy not found: " + copyCode);
            }
        });
    }

    public CopySummary checkoutCopy(String copyCode, String loanId) {
        return withRetry("inventory-service POST checkout", () -> {
            try {
                return inventoryClient.post()
                        .uri("/api/v1/inventory/copies/{copyCode}/checkout", copyCode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("loanId", loanId))
                        .retrieve()
                        .body(CopySummary.class);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new ResourceNotFoundException("Book copy not found: " + copyCode);
            } catch (HttpClientErrorException.Conflict ex) {
                throw new ConflictException("Book copy " + copyCode + " is not available for borrowing");
            }
        });
    }

    public CopySummary releaseCopy(String copyCode, String loanId) {
        return withRetry("inventory-service POST release", () -> {
            try {
                return inventoryClient.post()
                        .uri("/api/v1/inventory/copies/{copyCode}/release", copyCode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("loanId", loanId))
                        .retrieve()
                        .body(CopySummary.class);
            } catch (HttpClientErrorException.NotFound ex) {
                throw new ResourceNotFoundException("Book copy not found: " + copyCode);
            } catch (HttpClientErrorException.Conflict ex) {
                throw new ConflictException("Book copy " + copyCode + " cannot be released for loan " + loanId);
            }
        });
    }

    private <T> T withRetry(String operation, Supplier<T> action) {
        RuntimeException lastError = null;
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return action.get();
            } catch (ResourceAccessException | HttpServerErrorException ex) {
                lastError = ex;
                log.warn("Transient failure during {} (attempt {}/{}): {}",
                        operation, attempt + 1, maxRetries + 1, ex.getMessage());
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(150L * (attempt + 1));
                    } catch (InterruptedException interruptedException) {
                        Thread.currentThread().interrupt();
                        throw new BusinessRuleException("Upstream call interrupted during " + operation);
                    }
                }
            }
        }
        throw new BusinessRuleException("Upstream service unavailable during " + operation + ": "
                + (lastError != null ? lastError.getMessage() : "unknown error"));
    }

    public record MemberSummary(String id, String fullName, String cardStatus, boolean cardEligible) {
    }

    public record CopySummary(String copyCode, String bookId, String status, String heldByLoanId) {
    }
}
