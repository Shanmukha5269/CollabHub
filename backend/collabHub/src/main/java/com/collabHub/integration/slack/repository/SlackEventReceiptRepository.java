package com.collabHub.integration.slack.repository;

import com.collabHub.integration.slack.entity.SlackEventReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SlackEventReceiptRepository extends JpaRepository<SlackEventReceipt, String> {
}
