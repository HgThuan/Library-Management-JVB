package com.library.member.dto;

import com.library.member.entity.Member;

import java.time.Instant;
import java.time.LocalDate;

public record MemberResponse(
        String id,
        String fullName,
        String email,
        String phone,
        String studentCode,
        Member.Role role,
        String cardNumber,
        Member.CardStatus cardStatus,
        boolean cardEligible,
        LocalDate cardIssuedAt,
        LocalDate cardExpiresAt,
        Instant createdAt
) {
}
