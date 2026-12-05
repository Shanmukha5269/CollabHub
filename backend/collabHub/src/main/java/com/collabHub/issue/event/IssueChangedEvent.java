package com.collabHub.issue.event;

import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;

import java.time.LocalDate;

public record IssueChangedEvent(
        Long issueId,
        Long projectId,
        Action action,
        String title,
        String description,
        IssueType type,
        IssuePriority priority,
        IssueStatus status,
        LocalDate dueDate) {

    public enum Action {
        CREATE,
        UPDATE,
        STATUS
    }
}
