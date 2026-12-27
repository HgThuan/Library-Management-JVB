package com.library.member.dto;

import com.library.member.entity.Member;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

public record UpdateCardStatusRequest(
        @NotNull(message = "Card status is required")
        Member.CardStatus status,
        LocalDate expiresAt
) {
}
