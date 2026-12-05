package com.collabHub;

import com.collabHub.auth.security.JwtTokenProvider;
import com.collabHub.auth.service.AuthService;
import com.collabHub.common.exception.UserNotFoundException;
import com.collabHub.issue.dto.IssueImportData;
import com.collabHub.issue.entity.Issue;
import com.collabHub.issue.entity.IssuePriority;
import com.collabHub.issue.entity.IssueStatus;
import com.collabHub.issue.entity.IssueType;
import com.collabHub.issue.repository.IssueRepository;
import com.collabHub.issue.service.IssueService;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.user.entity.Role;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.entity.Workspace;
import com.collabHub.workspace.entity.WorkspaceMember;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.StringMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.time.LocalDate;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CollabHubApplicationTests {

	@LocalServerPort
	private int port;

	@MockitoBean
	private JwtTokenProvider jwtTokenProvider;

	@MockitoBean
	private AuthService authService;

	@MockitoBean
	private UserRepository userRepository;

	@MockitoBean
	private ProjectRepository projectRepository;

	@MockitoBean
	private WorkspaceMemberRepository workspaceMemberRepository;

	@MockitoBean
	private IssueRepository issueRepository;

	@Autowired
	private IssueService issueService;

	private WebSocketStompClient stompClient;
	private StompSession stompSession;

	@Test
	void contextLoads() {
	}

	@Test
	void refreshEndpointIsPublicButRejectsAnInvalidRefreshToken() throws Exception {
		when(authService.refreshAccessToken("invalid-refresh"))
				.thenThrow(new UserNotFoundException("Invalid refresh token"));
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("http://localhost:" + port + "/api/auth/refresh"))
				.header("Content-Type", "application/json")
				.POST(HttpRequest.BodyPublishers.ofString("{\"refreshToken\":\"invalid-refresh\"}"))
				.build();

		HttpResponse<String> response = HttpClient.newHttpClient()
				.send(request, HttpResponse.BodyHandlers.ofString());

		assertEquals(401, response.statusCode());
		assertTrue(response.body().contains("Invalid or expired refresh token"));
	}

	@Test
	void authenticatedMemberReceivesProjectBroadcastOverStomp() throws Exception {
		User member = User.builder().id(1L).email("stomp-member@example.com")
				.role(Role.USER).status(UserStatus.ACTIVE).build();
		Workspace workspace = Workspace.builder().id(10L).owner(member).suspended(false).build();
		Project project = Project.builder().id(42L).name("Platform").projectKey("PLAT")
				.workspace(workspace).issueCounter(1).build();
		Issue issue = Issue.builder().id(55L).issueKey("PLAT-1").title("Initial")
				.type(IssueType.TASK).priority(IssuePriority.MEDIUM).status(IssueStatus.TODO)
				.project(project).reporter(member).position(1000).build();
		when(jwtTokenProvider.validateToken("stomp-test-token")).thenReturn(true);
		when(jwtTokenProvider.getEmailFromToken("stomp-test-token")).thenReturn(member.getEmail());
		when(userRepository.findByEmail(member.getEmail())).thenReturn(Optional.of(member));
		when(projectRepository.findById(42L)).thenReturn(Optional.of(project));
		when(workspaceMemberRepository.existsByWorkspaceIdAndUserIdAndRemovedAtIsNull(10L, 1L))
				.thenReturn(true);
		when(workspaceMemberRepository.findByWorkspaceIdAndUserIdAndRemovedAtIsNull(10L, 1L))
				.thenReturn(Optional.of(mock(WorkspaceMember.class)));
		when(issueRepository.findById(55L)).thenReturn(Optional.of(issue));
		when(issueRepository.save(issue)).thenReturn(issue);

		stompClient = new WebSocketStompClient(new StandardWebSocketClient());
		stompClient.setMessageConverter(new StringMessageConverter());
		StompHeaders connectHeaders = new StompHeaders();
		connectHeaders.add("Authorization", "Bearer stomp-test-token");
		stompSession = stompClient.connectAsync(
				"ws://localhost:" + port + "/ws/messaging",
				new WebSocketHttpHeaders(),
				connectHeaders,
				new StompSessionHandlerAdapter() { })
				.get(10, TimeUnit.SECONDS);

		CountDownLatch messageReceived = new CountDownLatch(1);
		AtomicReference<String> receivedPayload = new AtomicReference<>();
		stompSession.subscribe("/topic/projects/42", new StompFrameHandler() {
			@Override
			public Type getPayloadType(StompHeaders headers) {
				return String.class;
			}

			@Override
			public void handleFrame(StompHeaders headers, Object payload) {
				receivedPayload.set((String) payload);
				messageReceived.countDown();
			}
		});
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		do {
			issueService.updateExternalIssue(55L, 42L,
					new IssueImportData("Updated", "Changed in Jira", IssueType.TASK,
							IssuePriority.HIGH, IssueStatus.IN_PROGRESS, LocalDate.of(2026, 12, 31)),
					member.getEmail());
		} while (!messageReceived.await(100, TimeUnit.MILLISECONDS)
				&& System.nanoTime() < deadline);

		assertTrue(messageReceived.getCount() == 0, "Issue service broadcast was not delivered");
		assertTrue(receivedPayload.get().contains("ISSUE_STATUS_CHANGED"));
	}

	@AfterEach
	void stopStompClient() {
		if (stompSession != null && stompSession.isConnected()) {
			stompSession.disconnect();
		}
		if (stompClient != null) {
			stompClient.stop();
		}
	}
}
