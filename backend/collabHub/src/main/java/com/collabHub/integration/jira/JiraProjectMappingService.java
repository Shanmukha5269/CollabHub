package com.collabHub.integration.jira;

import com.collabHub.common.exception.ProjectNotFoundException;
import com.collabHub.common.exception.UserAccessDeniedException;
import com.collabHub.common.exception.UserNotFoundException;
import com.collabHub.integration.jira.dto.JiraProjectMappingRequest;
import com.collabHub.integration.jira.dto.JiraProjectMappingResponse;
import com.collabHub.integration.jira.dto.JiraStatusMappings;
import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.integration.jira.repository.JiraIssueMappingRepository;
import com.collabHub.integration.jira.repository.JiraOutboxEventRepository;
import com.collabHub.integration.jira.repository.JiraProjectMappingRepository;
import com.collabHub.integration.jira.entity.JiraOutboxEvent;
import com.collabHub.issue.entity.Issue;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.issue.entity.IssueStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class JiraProjectMappingService {

    private final ProjectRepository projectRepository;
    private final JiraProjectMappingRepository mappingRepository;
    private final JiraIssueMappingRepository issueMappingRepository;
    private final JiraOutboxEventRepository outboxRepository;
    private final IssueRepository issueRepository;
    private final UserRepository userRepository;

    @Transactional
    public JiraProjectMappingResponse setMapping(Long projectId, JiraProjectMappingRequest request,
                                                 String userEmail) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with ID: " + projectId));
        requireWorkspaceOwner(project, userEmail);

        String jiraProjectKey = request.getJiraProjectKey().trim().toUpperCase(Locale.ROOT);
        mappingRepository.findByJiraProjectKey(jiraProjectKey)
                .filter(existing -> !existing.getProject().getId().equals(projectId))
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Jira project is already mapped");
                });

        Map<IssueStatus, String> statuses = createStatusMap(request.getStatuses());
        JiraProjectMapping mapping = mappingRepository.findByProjectId(projectId)
                .orElseGet(() -> JiraProjectMapping.builder().project(project).build());
        boolean newMapping = mapping.getId() == null;
        boolean projectKeyChanged = !newMapping && !jiraProjectKey.equals(mapping.getJiraProjectKey());
        boolean statusesChanged = newMapping || !mapping.getStatusMappings().equals(statuses);
        boolean changed = newMapping || projectKeyChanged || statusesChanged;
        if (projectKeyChanged) {
            issueMappingRepository.deleteByInternalProjectId(projectId);
        }

        mapping.setJiraProjectKey(jiraProjectKey);
        mapping.setStatusMappings(statuses);
        JiraProjectMapping saved = mappingRepository.save(mapping);
        if (changed) {
            queueExistingIssues(projectId, projectKeyChanged || newMapping);
        }
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public JiraProjectMappingResponse getMapping(Long projectId, String userEmail) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with ID: " + projectId));
        requireWorkspaceOwner(project, userEmail);
        JiraProjectMapping mapping = mappingRepository.findByProjectId(projectId)
                .orElseThrow(() -> new IllegalArgumentException("Project does not have a Jira mapping"));
        return toResponse(mapping);
    }

    @Transactional
    public void deleteMapping(Long projectId, String userEmail) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException("Project not found with ID: " + projectId));
        requireWorkspaceOwner(project, userEmail);
        mappingRepository.findByProjectId(projectId).ifPresent(mapping -> {
            issueMappingRepository.deleteByInternalProjectId(projectId);
            mappingRepository.delete(mapping);
        });
    }

    private void requireWorkspaceOwner(Project project, String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new UserNotFoundException("User not found with email: " + userEmail));
        if (user.getDeletedAt() != null || !UserStatus.ACTIVE.equals(user.getStatus())) {
            throw new UserAccessDeniedException("Only an active workspace owner can manage Jira mappings");
        }
        if (!project.getWorkspace().getOwner().getId().equals(user.getId())) {
            throw new UserAccessDeniedException("Only the workspace owner can manage Jira mappings");
        }
        if (project.getWorkspace().getSuspended()) {
            throw new UserAccessDeniedException("Cannot manage integrations for a suspended workspace");
        }
    }

    private Map<IssueStatus, String> createStatusMap(JiraStatusMappings statuses) {
        EnumMap<IssueStatus, String> result = new EnumMap<>(IssueStatus.class);
        result.put(IssueStatus.TODO, statuses.getTodo().trim());
        result.put(IssueStatus.IN_PROGRESS, statuses.getInProgress().trim());
        result.put(IssueStatus.IN_REVIEW, statuses.getInReview().trim());
        result.put(IssueStatus.DONE, statuses.getDone().trim());

        Set<String> normalizedNames = new HashSet<>();
        for (String name : result.values()) {
            if (!normalizedNames.add(name.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("Each CollabHub status must map to a distinct Jira status");
            }
        }
        return result;
    }

    private JiraProjectMappingResponse toResponse(JiraProjectMapping mapping) {
        Map<IssueStatus, String> names = mapping.getStatusMappings();
        JiraStatusMappings statuses = new JiraStatusMappings();
        statuses.setTodo(names.get(IssueStatus.TODO));
        statuses.setInProgress(names.get(IssueStatus.IN_PROGRESS));
        statuses.setInReview(names.get(IssueStatus.IN_REVIEW));
        statuses.setDone(names.get(IssueStatus.DONE));
        return JiraProjectMappingResponse.builder()
                .projectId(mapping.getProject().getId())
                .projectName(mapping.getProject().getName())
                .jiraProjectKey(mapping.getJiraProjectKey())
                .statuses(statuses)
                .build();
    }

    private void queueExistingIssues(Long projectId, boolean createIssues) {
        ArrayList<JiraOutboxEvent> events = new ArrayList<>();
        for (Issue issue : issueRepository.findAllByProjectId(projectId)) {
            String syncLabel = outboxRepository.findFirstByIssueIdOrderByIdDesc(issue.getId())
                    .map(JiraOutboxEvent::getSyncLabel)
                    .orElseGet(JiraSyncLabel::create);
            events.add(JiraOutboxEvent.builder()
                    .issueId(issue.getId())
                    .projectId(projectId)
                    .syncLabel(syncLabel)
                    .action(createIssues
                            ? JiraOutboxEvent.Action.CREATE
                            : JiraOutboxEvent.Action.STATUS)
                    .title(issue.getTitle())
                    .description(issue.getDescription())
                    .type(issue.getType())
                    .priority(issue.getPriority())
                    .issueStatus(issue.getStatus())
                    .dueDate(issue.getDueDate())
                    .nextAttemptAt(java.time.LocalDateTime.now())
                    .build());
        }
        outboxRepository.saveAll(events);
    }
}
