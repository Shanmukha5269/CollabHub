package com.collabHub.integration.jira.repository;

import com.collabHub.integration.jira.entity.JiraEventReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JiraEventReceiptRepository extends JpaRepository<JiraEventReceipt, String> {
}
