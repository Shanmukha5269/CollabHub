package com.collabHub.integration.jira;

import com.collabHub.integration.jira.entity.JiraProjectMapping;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueType;
import com.collabHub.project.entity.Project;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class JiraRestClientTest {

    private JiraProperties properties;
    private MockRestServiceServer server;
    private JiraRestClient client;

    @BeforeEach
    void setUp() {
        properties = new JiraProperties();
        properties.setBaseUrl("https://jira.example.com");
        properties.setEmail("api@example.com");
        properties.setApiToken("test-api-token");
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new JiraRestClient(properties, builder);
    }

    @Test
    void createsIssueWithBasicAuthAndAdfDescription() {
        String authorization = "Basic " + Base64.getEncoder().encodeToString(
                "api@example.com:test-api-token".getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo("https://jira.example.com/rest/api/3/issue"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", authorization))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.fields.project.key").value("PLAT"))
                .andExpect(jsonPath("$.fields.description.type").value("doc"))
                .andExpect(jsonPath("$.fields.description.content[0].content[0].text").value("First line"))
                .andExpect(jsonPath("$.fields.description.content[1].content[0].text").value("Second line"))
                .andExpect(jsonPath("$.fields.labels[0]").value("collabhub_sync_test-token"))
                .andRespond(withSuccess("{\"id\":\"10001\",\"key\":\"PLAT-1\"}", MediaType.APPLICATION_JSON));

        var reference = client.createIssue(
                Issue.builder().title("Example").description("First line\nSecond line")
                        .type(IssueType.TASK).priority(IssuePriority.MEDIUM).build(),
                JiraProjectMapping.builder().project(Project.builder().id(1L).build())
                        .jiraProjectKey("PLAT").build(),
                JiraSyncLabel.PREFIX + "test-token");

        assertEquals("10001", reference.id());
        assertEquals("PLAT-1", reference.key());
        server.verify();
    }

    @Test
    void transitionsToConfiguredStatusName() {
        server.expect(requestTo("https://jira.example.com/rest/api/3/issue/PLAT-2?fields=status"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"fields\":{\"status\":{\"name\":\"Open\"}}}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://jira.example.com/rest/api/3/issue/PLAT-2/transitions"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"transitions\":[{\"id\":\"31\",\"to\":{\"name\":\"Doing\"}}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://jira.example.com/rest/api/3/issue/PLAT-2/transitions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.transition.id").value("31"))
                .andRespond(withSuccess());

        client.transitionIssue("PLAT-2", com.collabHub.issue.entity.IssueStatus.IN_PROGRESS,
                java.util.Map.of(com.collabHub.issue.entity.IssueStatus.IN_PROGRESS, "Doing"));

        server.verify();
    }
}
