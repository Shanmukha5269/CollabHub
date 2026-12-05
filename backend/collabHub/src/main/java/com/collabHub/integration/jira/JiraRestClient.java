package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class JiraRestClient {

    private static final String API_PATH = "/rest/api/3";
    private final JiraProperties properties;
    private final RestClient restClient;

    @Autowired
    public JiraRestClient(JiraProperties properties) {
        this(properties, RestClient.builder());
    }

    JiraRestClient(JiraProperties properties, RestClient.Builder builder) {
        this.properties = properties;
        this.restClient = builder.build();
    }

    public JiraIssueReference findIssueBySyncLabel(String jiraProjectKey, String label) {
        String jql = "project = \"" + jiraProjectKey + "\" AND labels = \"" + label + "\"";
        URI uri = UriComponentsBuilder.fromUriString(baseUrl())
                .path(API_PATH + "/search/jql")
                .queryParam("jql", jql)
                .queryParam("fields", "id,key")
                .queryParam("maxResults", 2)
                .build()
                .encode()
                .toUri();
        JsonNode response = exchange(HttpMethod.GET, uri, null);
        JsonNode issues = response == null ? null : response.path("issues");
        if (issues == null || !issues.isArray() || issues.isEmpty()) {
            return null;
        }
        if (issues.size() > 1) {
            throw new JiraApiException("Multiple Jira issues share the CollabHub sync label " + label);
        }
        return reference(issues.get(0));
    }

    public JiraIssueReference createIssue(Issue issue, JiraProjectMapping mapping, String syncLabel) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("project", Map.of("key", mapping.getJiraProjectKey()));
        fields.put("issuetype", Map.of("name", jiraIssueTypeName(issue.getType())));
        fields.put("summary", issue.getTitle());
        fields.put("priority", Map.of("name", jiraPriorityName(issue.getPriority())));
        if (issue.getDescription() != null && !issue.getDescription().isBlank()) {
            fields.put("description", toAdf(issue.getDescription()));
        }
        if (issue.getDueDate() != null) {
            fields.put("duedate", issue.getDueDate().toString());
        }
        fields.put("labels", List.of(syncLabel));

        JsonNode response = exchange(HttpMethod.POST, apiUri("/issue"), Map.of("fields", fields));
        return reference(response);
    }

    public void updateIssue(Issue issue, JiraIssueReference reference) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("summary", issue.getTitle());
        fields.put("issuetype", Map.of("name", jiraIssueTypeName(issue.getType())));
        fields.put("description", issue.getDescription() == null ? null : toAdf(issue.getDescription()));
        fields.put("priority", Map.of("name", jiraPriorityName(issue.getPriority())));
        fields.put("duedate", issue.getDueDate() == null ? null : issue.getDueDate().toString());
        exchange(HttpMethod.PUT, apiUri("/issue/" + reference.key()), Map.of("fields", fields));
    }

    public void transitionIssue(String jiraIssueKey, IssueStatus targetStatus,
                                Map<IssueStatus, String> statusMappings) {
        String targetName = statusMappings.get(targetStatus);
        if (targetName == null || targetName.isBlank()) {
            throw new JiraApiException("No Jira status name is configured for " + targetStatus);
        }
        JsonNode issue = exchange(HttpMethod.GET,
                apiUri("/issue/" + jiraIssueKey + "?fields=status"), null);
        String currentStatus = text(issue == null ? null : issue.path("fields").path("status"), "name");
        if (targetName.equalsIgnoreCase(currentStatus)) {
            return;
        }

        JsonNode response = exchange(HttpMethod.GET, apiUri("/issue/" + jiraIssueKey + "/transitions"), null);
        JsonNode transitions = response == null ? null : response.path("transitions");
        if (transitions == null || !transitions.isArray()) {
            throw new JiraApiException("Jira did not return available transitions for " + jiraIssueKey);
        }
        for (JsonNode transition : transitions) {
            if (targetName.equalsIgnoreCase(text(transition.path("to"), "name"))) {
                String transitionId = text(transition, "id");
                exchange(HttpMethod.POST, apiUri("/issue/" + jiraIssueKey + "/transitions"),
                        Map.of("transition", Map.of("id", transitionId)));
                return;
            }
        }
        throw new JiraApiException("No available Jira transition reaches configured status '" + targetName
                + "' for issue " + jiraIssueKey);
    }

    private JsonNode exchange(HttpMethod method, URI uri, Object body) {
        if (!properties.hasApiCredentials()) {
            throw new JiraApiException("Jira API credentials are not configured");
        }
        String credentials = properties.getEmail() + ":" + properties.getApiToken();
        String authorization = "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
        try {
            RestClient.RequestBodySpec request = restClient.method(method)
                    .uri(uri)
                    .header("Authorization", authorization)
                    .accept(MediaType.APPLICATION_JSON)
                    .contentType(MediaType.APPLICATION_JSON);
            if (body != null) {
                request.body(body);
            }
            return request.retrieve().body(JsonNode.class);
        } catch (RestClientResponseException exception) {
            String response = exception.getResponseBodyAsString();
            if (response.length() > 500) {
                response = response.substring(0, 500);
            }
            throw new JiraApiException("Jira API returned HTTP " + exception.getStatusCode()
                    + (response.isBlank() ? "" : ": " + response), exception);
        } catch (RestClientException exception) {
            throw new JiraApiException("Jira API request failed: " + exception.getMessage(), exception);
        }
    }

    private URI apiUri(String path) {
        return URI.create(baseUrl() + API_PATH + path);
    }

    private String baseUrl() {
        if (!properties.hasApiCredentials()) {
            throw new JiraApiException("Jira API credentials are not configured");
        }
        String value = properties.getBaseUrl().trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private JiraIssueReference reference(JsonNode response) {
        String id = text(response, "id");
        String key = text(response, "key");
        if (id == null || key == null) {
            throw new JiraApiException("Jira API response did not contain an issue ID and key");
        }
        return new JiraIssueReference(id, key);
    }

    private String jiraIssueTypeName(IssueType type) {
        return switch (type) {
            case TASK -> "Task";
            case BUG -> "Bug";
            case STORY -> "Story";
        };
    }

    private String jiraPriorityName(IssuePriority priority) {
        return switch (priority) {
            case LOW -> "Low";
            case MEDIUM -> "Medium";
            case HIGH -> "High";
            case CRITICAL -> "Highest";
        };
    }

    private Map<String, Object> toAdf(String description) {
        List<Map<String, Object>> paragraphs = new ArrayList<>();
        for (String line : description.split("\\R", -1)) {
            Map<String, Object> paragraph = new LinkedHashMap<>();
            paragraph.put("type", "paragraph");
            if (!line.isEmpty()) {
                paragraph.put("content", List.of(Map.of("type", "text", "text", line)));
            }
            paragraphs.add(paragraph);
        }
        return Map.of("type", "doc", "version", 1, "content", paragraphs);
    }

    private String text(JsonNode node, String fieldName) {
        if (node == null) {
            return null;
        }
        JsonNode value = node.path(fieldName);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }

    public record JiraIssueReference(String id, String key) {
    }
}
