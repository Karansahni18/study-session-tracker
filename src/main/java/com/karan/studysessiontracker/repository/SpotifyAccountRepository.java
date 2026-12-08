package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.SpotifyAccount;
import com.karan.studysessiontracker.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SpotifyAccountRepository extends JpaRepository<SpotifyAccount, Long> {

    Optional<SpotifyAccount> findByUser(User user);

    void deleteByUser(User user);
}
