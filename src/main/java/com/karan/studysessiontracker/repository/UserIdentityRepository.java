package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserIdentity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserIdentityRepository extends JpaRepository<UserIdentity, Long> {

    @Query("""
            select i from UserIdentity i join fetch i.user
            where i.provider = :provider and i.providerUserId = :providerUserId
            """)
    Optional<UserIdentity> findByProviderSubject(@Param("provider") String provider,
                                                 @Param("providerUserId") String providerUserId);

    List<UserIdentity> findByUser(User user);
}
