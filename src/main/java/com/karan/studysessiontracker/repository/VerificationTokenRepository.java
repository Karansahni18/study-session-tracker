package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.VerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface VerificationTokenRepository extends JpaRepository<VerificationToken, Long> {

    @Query("select t from VerificationToken t join fetch t.user where t.tokenHash = :hash")
    Optional<VerificationToken> findByTokenHashWithUser(@Param("hash") String hash);

    /** Makes every earlier unused token of the same kind for this user unusable. */
    @Modifying
    @Query("""
            update VerificationToken t set t.usedAt = :now
            where t.user = :user and t.purpose = :purpose and t.usedAt is null
            """)
    int invalidateOpenTokens(@Param("user") User user,
                             @Param("purpose") VerificationToken.Purpose purpose,
                             @Param("now") Instant now);

    @Modifying
    @Query("delete from VerificationToken t where t.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}
