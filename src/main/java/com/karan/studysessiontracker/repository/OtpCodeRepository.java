package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.OtpCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {

    Optional<OtpCode> findFirstByPhoneAndPurposeAndUsedAtIsNullOrderByCreatedAtDescIdDesc(String phone, String purpose);

    long countByPhoneAndCreatedAtAfter(String phone, Instant since);

    @Modifying
    @Query("delete from OtpCode c where c.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
