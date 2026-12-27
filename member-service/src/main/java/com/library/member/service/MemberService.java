package com.library.member.service;

import com.library.common.exception.ConflictException;
import com.library.common.exception.ResourceNotFoundException;
import com.library.member.dto.CreateMemberRequest;
import com.library.member.dto.MemberResponse;
import com.library.member.dto.UpdateCardStatusRequest;
import com.library.member.entity.Member;
import com.library.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class MemberService {
    private static final Logger log = LoggerFactory.getLogger(MemberService.class);

    private final MemberRepository memberRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public MemberResponse createMember(CreateMemberRequest request) {
        String email = request.email().trim().toLowerCase();
        if (memberRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("Member email already exists");
        }
        if (request.studentCode() != null && !request.studentCode().isBlank()
                && memberRepository.existsByStudentCode(request.studentCode().trim())) {
            throw new ConflictException("Student code already exists");
        }

        int months = (request.cardValidityMonths() != null && request.cardValidityMonths() > 0)
                ? request.cardValidityMonths()
                : 12;
        LocalDate today = LocalDate.now();

        String passwordHash = (request.password() != null && !request.password().isBlank())
                ? passwordEncoder.encode(request.password())
                : null;

        Member saved = memberRepository.save(Member.builder()
                .fullName(request.fullName().trim())
                .email(email)
                .phone(request.phone())
                .studentCode(normalize(request.studentCode()))
                .passwordHash(passwordHash)
                .role(request.role() != null ? request.role() : Member.Role.READER)
                .cardNumber("CARD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .cardStatus(Member.CardStatus.ACTIVE)
                .cardIssuedAt(today)
                .cardExpiresAt(today.plusMonths(months))
                .build());

        log.info("Created member id={} cardNumber={} role={}", saved.getId(), saved.getCardNumber(), saved.getRole());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public MemberResponse getMemberById(String id) {
        Member member = memberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found: " + id));
        return toResponse(member);
    }

    @Transactional(readOnly = true)
    public Page<MemberResponse> listMembers(Pageable pageable) {
        return memberRepository.findAll(pageable).map(this::toResponse);
    }

    @Transactional
    public MemberResponse updateCardStatus(String id, UpdateCardStatusRequest request) {
        Member member = memberRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found: " + id));

        member.setCardStatus(request.status());
        if (request.expiresAt() != null) {
            member.setCardExpiresAt(request.expiresAt());
        }

        Member saved = memberRepository.save(member);
        log.info("Updated card status memberId={} status={}", saved.getId(), saved.getCardStatus());
        return toResponse(saved);
    }

    private String normalize(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private MemberResponse toResponse(Member member) {
        return new MemberResponse(
                member.getId(),
                member.getFullName(),
                member.getEmail(),
                member.getPhone(),
                member.getStudentCode(),
                member.getRole(),
                member.getCardNumber(),
                member.getCardStatus(),
                member.isCardCurrentlyActive(LocalDate.now()),
                member.getCardIssuedAt(),
                member.getCardExpiresAt(),
                member.getCreatedAt()
        );
    }
}
