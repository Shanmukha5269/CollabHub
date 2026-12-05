package com.collabHub.integration.slack.repository;

import com.collabHub.integration.slack.entity.SlackOutboxEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SlackOutboxEventRepository extends JpaRepository<SlackOutboxEvent, Long> {

    @Query("SELECT e.id FROM SlackOutboxEvent e WHERE e.status = :pending " +
            "AND e.nextAttemptAt <= :now AND NOT EXISTS (" +
            "SELECT previous.id FROM SlackOutboxEvent previous " +
            "WHERE previous.messageId = e.messageId AND previous.id < e.id " +
            "AND previous.status = :pending) ORDER BY e.id")
    List<Long> findReadyIds(
            @Param("now") LocalDateTime now,
            @Param("pending") SlackOutboxEvent.Status pending,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM SlackOutboxEvent e WHERE e.id = :id")
    Optional<SlackOutboxEvent> findByIdForUpdate(@Param("id") Long id);
}
