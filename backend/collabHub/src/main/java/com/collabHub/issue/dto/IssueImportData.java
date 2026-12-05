package com.collabHub.issue.dto;

import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;

import java.time.LocalDate;

public record IssueImportData(
        String title,
        String description,
        IssueType type,
        IssuePriority priority,
        IssueStatus status,
        LocalDate dueDate) {
}
