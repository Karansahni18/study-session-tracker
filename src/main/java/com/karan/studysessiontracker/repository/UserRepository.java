package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    Optional<User> findFirstByPhoneAndPhoneVerifiedTrue(String phone);

    boolean existsByPhoneAndPhoneVerifiedTrueAndIdNot(String phone, Long id);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    long countByRole(Role role);

    long countByStatus(AccountStatus status);

    long countByCreatedAtAfter(java.time.Instant since);

    @Query("""
            select u from User u
            where :q is null
               or lower(u.username) like lower(concat('%', :q, '%'))
               or lower(u.email) like lower(concat('%', :q, '%'))
               or lower(u.displayName) like lower(concat('%', :q, '%'))
            """)
    Page<User> search(@Param("q") String q, Pageable pageable);
}
