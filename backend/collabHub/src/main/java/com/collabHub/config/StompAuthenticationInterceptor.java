package com.collabHub.config;

import com.collabHub.channel.entity.Channel;
import com.collabHub.channel.repository.ChannelRepository;
import com.collabHub.common.exception.UserBannedException;
import com.collabHub.project.entity.Project;
import com.collabHub.project.repository.ProjectRepository;
import com.collabHub.user.entity.User;
import com.collabHub.user.entity.UserStatus;
import com.collabHub.user.repository.UserRepository;
import com.collabHub.workspace.repository.WorkspaceMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class StompAuthenticationInterceptor implements ChannelInterceptor {

    private final com.collabHub.auth.security.JwtTokenProvider jwtTokenProvider;
    private final UserRepository userRepository;
    private final ChannelRepository channelRepository;
    private final ProjectRepository projectRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;

    @Override
    @Transactional(readOnly = true)
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            throw new AccessDeniedException("Invalid STOMP frame");
        }

        if (accessor.getCommand() == StompCommand.CONNECT) {
            authenticate(accessor);
        } else if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            authorizeSubscription(accessor.getUser(), accessor.getDestination());
        } else if (accessor.getCommand() == StompCommand.SEND) {
            throw new AccessDeniedException("Client message publishing is not supported");
        }

        return message;
    }

    private void authenticate(StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new AccessDeniedException("A bearer token is required to connect");
        }

        String token = authorization.substring(7);
        if (!jwtTokenProvider.validateToken(token)) {
            throw new AccessDeniedException("Invalid bearer token");
        }

        String email = jwtTokenProvider.getEmailFromToken(token);
        User user = findActiveUser(email);
        accessor.setUser(new UsernamePasswordAuthenticationToken(
                user.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
    }

    private void authorizeSubscription(java.security.Principal principal, String destination) {
        if (principal == null) {
            throw new AccessDeniedException("Authenticate before subscribing");
        }

        User user = findActiveUser(principal.getName());
        if (destination == null) {
            throw new AccessDeniedException("A subscription destination is required");
        }

        String[] parts = destination.split("/");
        if (parts.length == 5 && "".equals(parts[0]) && "topic".equals(parts[1])
                && "channels".equals(parts[2]) && "messages".equals(parts[4])) {
            authorizeChannelSubscription(user, parseId(parts[3]));
            return;
        }

        if (parts.length == 4 && "".equals(parts[0]) && "topic".equals(parts[1])
                && "projects".equals(parts[2])) {
            authorizeProjectSubscription(user, parseId(parts[3]));
            return;
        }

        throw new AccessDeniedException("Subscription destination is not allowed");
    }

    private void authorizeChannelSubscription(User user, Long channelId) {
        Channel target = channelRepository.findById(channelId)
                .orElseThrow(() -> new AccessDeniedException("Channel is not available"));
        if (target.getWorkspace().getSuspended()
                || !workspaceMemberRepository.existsByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                        target.getWorkspace().getId(), user.getId())
                || (target.getIsPrivate() && !channelRepository.existsByIdAndMembers_Id(channelId, user.getId()))) {
            throw new AccessDeniedException("You do not have access to this channel");
        }
    }

    private void authorizeProjectSubscription(User user, Long projectId) {
        Project target = projectRepository.findById(projectId)
                .orElseThrow(() -> new AccessDeniedException("Project is not available"));
        if (target.getWorkspace().getSuspended()
                || !workspaceMemberRepository.existsByWorkspaceIdAndUserIdAndRemovedAtIsNull(
                        target.getWorkspace().getId(), user.getId())) {
            throw new AccessDeniedException("You do not have access to this project");
        }
    }

    private User findActiveUser(String email) {
        Optional<User> userResult = userRepository.findByEmail(email);
        User user = userResult.orElseThrow(() -> new AccessDeniedException("User is not available"));
        if (UserStatus.BANNED.equals(user.getStatus())) {
            throw new UserBannedException("Your account has been banned");
        }
        if (user.getDeletedAt() != null || !UserStatus.ACTIVE.equals(user.getStatus())) {
            throw new AccessDeniedException("User is not active");
        }
        return user;
    }

    private Long parseId(String rawId) {
        try {
            return Long.valueOf(rawId);
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("Subscription destination is not allowed");
        }
    }
}
