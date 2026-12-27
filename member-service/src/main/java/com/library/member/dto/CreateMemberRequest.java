package com.library.member.dto;

import com.library.member.entity.Member;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record CreateMemberRequest(
        @NotBlank(message = "Full name is required")
        String fullName,
        @NotBlank(message = "Email is required")
        @Email(message = "Email format is invalid")
        String email,
        String phone,
        String studentCode,
        String password,
        Member.Role role,
        Integer cardValidityMonths
) {
}
