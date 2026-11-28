package com.companyos.backend.repository;

import com.companyos.backend.entity.EmailChangeRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface EmailChangeRequestRepository extends JpaRepository<EmailChangeRequest, Long> {

    Optional<EmailChangeRequest> findByTokenHash(String tokenHash);

    List<EmailChangeRequest> findByUserIdAndUsedFalse(Long userId);

    Optional<EmailChangeRequest> findFirstByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<EmailChangeRequest> findFirstByUserIdAndUsedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
            Long userId, Instant now);
}
