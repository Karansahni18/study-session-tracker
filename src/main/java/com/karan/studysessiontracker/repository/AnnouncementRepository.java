package com.karan.studysessiontracker.repository;

import com.karan.studysessiontracker.entity.Announcement;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AnnouncementRepository extends JpaRepository<Announcement, Long> {

    @Query("select a from Announcement a where a.expiresAt is null or a.expiresAt > :now order by a.createdAt desc, a.id desc")
    List<Announcement> findActive(@Param("now") Instant now, Pageable pageable);

    List<Announcement> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}
