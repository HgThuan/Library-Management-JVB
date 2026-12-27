package com.library.member;

import com.library.common.exception.ConflictException;
import com.library.member.dto.CreateMemberRequest;
import com.library.member.dto.MemberResponse;
import com.library.member.entity.Member;
import com.library.member.repository.MemberRepository;
import com.library.member.service.MemberService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MemberServiceTest {
    @Mock
    private MemberRepository memberRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @InjectMocks
    private MemberService memberService;

    @Test
    void createMember_encodesPasswordAndCreatesActiveCard() {
        CreateMemberRequest request = new CreateMemberRequest(
                "Nguyen Van A", "a@example.com", "0901234567", "SV001", "secret123", Member.Role.READER, 12
        );
        when(memberRepository.existsByEmailIgnoreCase("a@example.com")).thenReturn(false);
        when(memberRepository.existsByStudentCode("SV001")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(memberRepository.save(any(Member.class))).thenAnswer(inv -> {
            Member m = inv.getArgument(0);
            m.setId("m1");
            return m;
        });

        MemberResponse response = memberService.createMember(request);

        assertThat(response.id()).isEqualTo("m1");
        assertThat(response.cardStatus()).isEqualTo(Member.CardStatus.ACTIVE);
        assertThat(response.cardEligible()).isTrue();
        assertThat(response.cardNumber()).startsWith("CARD-");
    }

    @Test
    void createMember_duplicateEmail_throwsConflict() {
        CreateMemberRequest request = new CreateMemberRequest(
                "Nguyen Van B", "dup@example.com", null, null, null, Member.Role.READER, 6
        );
        when(memberRepository.existsByEmailIgnoreCase("dup@example.com")).thenReturn(true);

        assertThatThrownBy(() -> memberService.createMember(request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void expiredCard_isNotCurrentlyActive() {
        Member member = Member.builder()
                .cardStatus(Member.CardStatus.ACTIVE)
                .cardExpiresAt(LocalDate.now().minusDays(1))
                .build();

        assertThat(member.isCardCurrentlyActive(LocalDate.now())).isFalse();
    }
}
