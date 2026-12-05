package com.collabHub.integration.jira.repository;

import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface JiraOutboxEventRepository extends JpaRepository<JiraOutboxEvent, Long> {

    @Modifying
    @Query("DELETE FROM JiraOutboxEvent event WHERE event.issueId = :issueId")
    void deleteByIssueId(@Param("issueId") Long issueId);

    @Modifying
    @Query("DELETE FROM JiraOutboxEvent event WHERE event.projectId = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);

    Optional<JiraOutboxEvent> findFirstByIssueIdOrderByIdDesc(Long issueId);

    Optional<JiraOutboxEvent> findFirstBySyncLabelOrderByIdDesc(String syncLabel);

    @Query("SELECT e.id FROM JiraOutboxEvent e WHERE e.status = :pending " +
            "AND e.nextAttemptAt <= :now AND NOT EXISTS (" +
            "SELECT previous.id FROM JiraOutboxEvent previous " +
            "WHERE previous.issueId = e.issueId AND previous.id < e.id " +
            "AND previous.status = :pending) ORDER BY e.id")
    List<Long> findReadyIds(
            @Param("now") LocalDateTime now,
            @Param("pending") JiraOutboxEvent.Status pending,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM JiraOutboxEvent e WHERE e.id = :id")
    Optional<JiraOutboxEvent> findByIdForUpdate(@Param("id") Long id);
}
