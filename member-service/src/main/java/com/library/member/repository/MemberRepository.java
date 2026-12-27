package com.library.member.repository;

import com.library.member.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, String> {
    boolean existsByEmailIgnoreCase(String email);

    boolean existsByStudentCode(String studentCode);

    Optional<Member> findByEmailIgnoreCase(String email);

    Optional<Member> findByCardNumber(String cardNumber);
}
