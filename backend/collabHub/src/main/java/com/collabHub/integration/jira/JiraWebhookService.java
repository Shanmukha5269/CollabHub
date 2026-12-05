package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraEventReceipt;
import com.collabHub.integration.jira.entity.JiraIssueMapping;
import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.integration.jira.repository.JiraEventReceiptRepository;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.issue.dto.IssueImportData;
import com.collabHub.issue.dto.IssueResponseDTO;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.issue.service.IssueService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.Locale;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class JiraWebhookService {

    private final ObjectMapper objectMapper;
    private final JiraProperties properties;
    private final JiraProjectMappingRepository projectMappingRepository;
    private final JiraIssueMappingRepository issueMappingRepository;
    private final JiraEventReceiptRepository eventReceiptRepository;
    private final JiraOutboxEventRepository outboxRepository;
    private final IssueRepository issueRepository;
    private final IssueService issueService;

    @Transactional
    public void processVerifiedRequest(String eventId, String rawBody) {
        if (eventId == null || eventId.isBlank() || eventId.length() > 100) {
            throw new IllegalArgumentException("X-Atlassian-Webhook-Identifier is missing or invalid");
        }
        if (eventReceiptRepository.existsById(eventId)) {
            return;
        }
        eventReceiptRepository.saveAndFlush(JiraEventReceipt.builder().eventId(eventId).build());

        JsonNode payload = readPayload(rawBody);
        String eventType = text(payload, "webhookEvent");
        if (!"jira:issue_created".equals(eventType) && !"jira:issue_updated".equals(eventType)) {
            return;
        }
        JsonNode issueNode = payload.path("issue");
        String jiraIssueId = text(issueNode, "id");
        String jiraIssueKey = text(issueNode, "key");
        JsonNode fields = issueNode.path("fields");
        String jiraProjectKey = text(fields.path("project"), "key");
        if (jiraIssueId == null || jiraIssueKey == null || jiraProjectKey == null || fields.isMissingNode()) {
            throw unavailable("Jira webhook does not include issue identifiers and fields");
        }

        JiraProjectMapping projectMapping = projectMappingRepository
                .findByJiraProjectKey(jiraProjectKey.toUpperCase(Locale.ROOT)).orElse(null);
        if (projectMapping == null) {
            return;
        }
        IssueImportData data = parseIssue(fields, projectMapping);
        JiraIssueMapping issueMapping = findIssueMapping(jiraIssueId, jiraIssueKey).orElse(null);
        if (issueMapping == null) {
            boolean hasSyncLabel = hasCollabHubSyncLabel(fields.path("labels"));
            issueMapping = linkCollabHubIssue(fields, jiraIssueId, jiraIssueKey, projectMapping);
            if (hasSyncLabel && issueMapping == null) {
                return;
            }
        }
        if (issueMapping == null) {
            importIssue(data, jiraIssueId, jiraIssueKey, projectMapping);
            return;
        }
        if (!issueMapping.getIssue().getProject().getId().equals(projectMapping.getProject().getId())) {
            throw unavailable("Jira issue mapping does not match the mapped project");
        }

        issueMapping.setJiraIssueId(jiraIssueId);
        issueMapping.setJiraIssueKey(jiraIssueKey);
        issueMappingRepository.save(issueMapping);
        issueService.updateExternalIssue(issueMapping.getIssue().getId(),
                projectMapping.getProject().getId(), data, requireIntegrationUserEmail());
    }

    private Optional<JiraIssueMapping> findIssueMapping(String issueId, String issueKey) {
        return issueMappingRepository.findByJiraIssueId(issueId)
                .or(() -> issueMappingRepository.findByJiraIssueKey(issueKey));
    }

    private JiraIssueMapping linkCollabHubIssue(JsonNode fields, String jiraIssueId, String jiraIssueKey,
                                               JiraProjectMapping projectMapping) {
        JsonNode labels = fields.path("labels");
        if (!labels.isArray()) {
            return null;
        }
        for (JsonNode labelNode : labels) {
            String label = labelNode.asString();
            if (!label.startsWith(JiraSyncLabel.PREFIX)) {
                continue;
            }
            JiraOutboxEvent event = outboxRepository.findFirstBySyncLabelOrderByIdDesc(label).orElse(null);
            if (event == null || !event.getProjectId().equals(projectMapping.getProject().getId())) {
                return null;
            }
            Long issueId = event.getIssueId();
            Issue internalIssue = issueRepository.findById(issueId).orElse(null);
            if (internalIssue == null
                    || !internalIssue.getProject().getId().equals(projectMapping.getProject().getId())) {
                return null;
            }
            JiraIssueMapping existing = issueMappingRepository.findByIssueId(issueId).orElse(null);
            if (existing != null) {
                if (!existing.getJiraIssueId().equals(jiraIssueId)) {
                    throw unavailable("CollabHub issue is already linked to a different Jira issue");
                }
                return existing;
            }
            return issueMappingRepository.save(JiraIssueMapping.builder()
                    .issue(internalIssue)
                    .jiraIssueId(jiraIssueId)
                    .jiraIssueKey(jiraIssueKey)
                    .build());
        }
        return null;
    }

    private boolean hasCollabHubSyncLabel(JsonNode labels) {
        if (!labels.isArray()) {
            return false;
        }
        for (JsonNode label : labels) {
            if (label.asString().startsWith(JiraSyncLabel.PREFIX)) {
                return true;
            }
        }
        return false;
    }

    private void importIssue(IssueImportData data, String jiraIssueId, String jiraIssueKey,
                             JiraProjectMapping projectMapping) {
        IssueResponseDTO imported = issueService.importExternalIssue(
                projectMapping.getProject().getId(), data, requireIntegrationUserEmail());
        issueMappingRepository.save(JiraIssueMapping.builder()
                .issue(issueRepository.getReferenceById(imported.getId()))
                .jiraIssueId(jiraIssueId)
                .jiraIssueKey(jiraIssueKey)
                .build());
    }

    private IssueImportData parseIssue(JsonNode fields, JiraProjectMapping projectMapping) {
        String title = text(fields, "summary");
        String typeName = text(fields.path("issuetype"), "name");
        String jiraStatus = text(fields.path("status"), "name");
        if (title == null || title.isBlank() || typeName == null || jiraStatus == null) {
            throw unavailable("Jira webhook issue is missing its summary, type, or status");
        }

        IssueType type;
        try {
            type = IssueType.valueOf(typeName.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_'));
        } catch (IllegalArgumentException exception) {
            throw unavailable("Unsupported Jira issue type: " + typeName);
        }

        IssueStatus status = projectMapping.getStatusMappings().entrySet().stream()
                .filter(entry -> entry.getValue().equalsIgnoreCase(jiraStatus.trim()))
                .map(java.util.Map.Entry::getKey)
                .findFirst()
                .orElseThrow(() -> unavailable("Jira status is not mapped for this project: " + jiraStatus));

        String priorityName = text(fields.path("priority"), "name");
        IssuePriority priority = parsePriority(priorityName);
        LocalDate dueDate = parseDueDate(text(fields, "duedate"));
        return new IssueImportData(title.trim(), description(fields.path("description")),
                type, priority, status, dueDate);
    }

    private IssuePriority parsePriority(String name) {
        if (name == null || name.isBlank()) {
            return IssuePriority.MEDIUM;
        }
        return switch (name.trim().toLowerCase(Locale.ROOT)) {
            case "lowest", "low", "minor" -> IssuePriority.LOW;
            case "medium", "normal" -> IssuePriority.MEDIUM;
            case "high", "major" -> IssuePriority.HIGH;
            case "highest", "critical", "blocker" -> IssuePriority.CRITICAL;
            default -> throw unavailable("Unsupported Jira priority: " + name);
        };
    }

    private LocalDate parseDueDate(String dueDate) {
        if (dueDate == null || dueDate.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(dueDate);
        } catch (java.time.DateTimeException exception) {
            throw unavailable("Jira due date is not a valid ISO date");
        }
    }

    private String description(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asString();
        }
        StringBuilder result = new StringBuilder();
        appendAdf(node, result);
        while (!result.isEmpty() && result.charAt(result.length() - 1) == '\n') {
            result.setLength(result.length() - 1);
        }
        return result.isEmpty() ? null : result.toString();
    }

    private void appendAdf(JsonNode node, StringBuilder result) {
        if (node.isArray()) {
            node.forEach(child -> appendAdf(child, result));
            return;
        }
        if (!node.isObject()) {
            return;
        }
        String text = text(node, "text");
        if (text != null) {
            result.append(text);
            return;
        }
        if ("hardBreak".equals(text(node, "type"))) {
            result.append('\n');
            return;
        }
        JsonNode content = node.path("content");
        if (content.isArray()) {
            content.forEach(child -> appendAdf(child, result));
        }
        if ("paragraph".equals(text(node, "type"))
                && (result.isEmpty() || result.charAt(result.length() - 1) != '\n')) {
            result.append('\n');
        }
    }

    private String requireIntegrationUserEmail() {
        if (properties.getIntegrationUserEmail() == null || properties.getIntegrationUserEmail().isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Jira integration user is not configured");
        }
        return properties.getIntegrationUserEmail();
    }

    private JsonNode readPayload(String rawBody) {
        try {
            return objectMapper.readTree(rawBody);
        } catch (tools.jackson.core.JacksonException exception) {
            throw new IllegalArgumentException("Invalid Jira request JSON", exception);
        }
    }

    private String text(JsonNode node, String fieldName) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.path(fieldName);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }

    private ResponseStatusException unavailable(String message) {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, message);
    }
}
