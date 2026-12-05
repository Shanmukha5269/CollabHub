# 05 — Message Service & Real-Time Infrastructure (WebSocket/STOMP)

> Prerequisite: `00-OVERVIEW-AND-ARCHITECTURE.md`, `04-CHANNEL-SERVICE.md`. This doc covers both the `message` module *and* the cross-cutting WebSocket configuration (`config/StompWebSocketConfig.java`, `listener/WebSocketConnectListener.java`), because they only make sense together — messaging is the primary consumer of the real-time layer (the `issue`/`sprint` modules also reuse it for board updates, referenced briefly at the end).

---

## 1. Purpose & Responsibility

The `message` module handles:

- **Sending, editing, deleting messages** inside a channel.
- **Reactions** (emoji) on messages.
- **@Mentions** of other users within a message.
- **Real-time delivery** — the moment a message is created/edited/deleted/reacted-to, every connected client subscribed to that channel receives a push update, without polling.

## 2. Package Structure

```
message/
 ├── controller/MessageController.java
 ├── dto/  SendMessageDTO, MessageResponseDTO, AddReactionDTO, ...
 ├── entity/ Message.java
 ├── repository/MessageRepository.java
 └── service/ MessageService.java / MessageServiceImpl.java

config/
 └── StompWebSocketConfig.java     ← registers the /ws/messaging endpoint & broker
listener/
 └── WebSocketConnectListener.java ← logs socket connect/disconnect events
```

---

## 3. Two Different Communication Styles, Working Together

This is the single most important concept to understand before reading any code: **CollabHub does not send chat messages over the WebSocket.** The actual create operation is a normal authenticated REST request. The WebSocket broadcasts updates only to authenticated users who are authorized for the destination.

- **Write path:** `POST /api/channels/{channelId}/messages` (HTTP, JWT-authenticated) → validated and persisted to Postgres → service pushes the saved message onto a STOMP topic.
- **Read/live-update path:** the frontend opens one WebSocket connection per session and sends its JWT on STOMP `CONNECT`. It subscribes to `/topic/channels/{channelId}/messages`; each subscription is checked against current workspace and channel membership.

**Why split it this way instead of sending messages *through* the socket (e.g. a STOMP `@MessageMapping("/chat.send")` handler)?**

1. **Security clarity.** REST writes use the existing JWT filter. STOMP `CONNECT` separately validates the same JWT, and `SUBSCRIBE` checks active workspace membership and private-channel membership before accepting the destination.
2. **Consistency with the rest of the API.** Every other module (channels, projects, issues) is pure REST. Keeping message *creation* REST-based means a client library/SDK only needs one request-authentication story for the whole app; the socket is purely a "push notifications" side-channel, not an alternate way to mutate data.
3. **Reliability.** An HTTP `POST` gets a definitive synchronous response (`201 Created` + the saved message, or a clear error) that the sender's own UI can react to immediately, independent of whether their WebSocket connection happens to be healthy at that exact moment. The broadcast to *other* clients is a separate, best-effort concern layered on top.

---

## 4. `StompWebSocketConfig` — Broker Setup

```java
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class StompWebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final StompAuthenticationInterceptor stompAuthenticationInterceptor;

    @Value("${app.websocket.allowed-origins}")
    private String allowedOrigins;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/messaging")
                .setAllowedOriginPatterns(allowedOrigins.split("\\s*,\\s*"));
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.setApplicationDestinationPrefixes("/app");
        registry.enableSimpleBroker("/topic", "/queue");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(stompAuthenticationInterceptor);
    }
}
```

- **`@EnableWebSocketMessageBroker`** — turns on Spring's STOMP-over-WebSocket support and activates this configuration class.
- **`/ws/messaging`** is the STOMP endpoint. Its allowed origins come from `WEBSOCKET_ALLOWED_ORIGINS` (default: `http://localhost:8800,http://127.0.0.1:8800`), not a wildcard.
- **`StompAuthenticationInterceptor`** requires a valid `Authorization: Bearer <JWT>` header on `CONNECT`, rejects inactive/banned users, and authorizes `SUBSCRIBE` only for `/topic/channels/{channelId}/messages` and `/topic/projects/{projectId}` when the user has current access. Legacy global `/topic/messages` subscriptions are rejected.
- Client `SEND` frames are rejected; writes continue to use authenticated REST endpoints.
- **`enableSimpleBroker("/topic", "/queue")`** is an in-memory broker. It works for a single backend instance; multi-instance deployments need an external STOMP broker relay.

### `WebSocketConnectListener` — connection lifecycle logging

```java
@Component
@Slf4j
public class WebSocketConnectListener {

    @EventListener
    public void handleWebSocketConnectListener(SessionConnectedEvent event) {
        log.info("New WebSocket connection established");
    }

    @EventListener
    public void handleWebSocketDisconnectListener(SessionDisconnectEvent event) {
        log.info("WebSocket connection closed");
    }
}
```

`@EventListener` hooks into Spring's application event system — `SessionConnectedEvent`/`SessionDisconnectEvent` are published automatically by Spring's STOMP support whenever a client's socket connects/disconnects. This listener is purely observational (logging only) — it doesn't currently track *who* connected or maintain any online-presence registry, but it's the natural place such a feature (e.g. "show a green dot next to online users") would be built out from in the future.

---

## 5. How a Service Broadcasts — `SimpMessagingTemplate`

Every real-time push in this codebase (from `message`, and also from `issue`/`sprint` for board updates) goes through one Spring-managed bean: `SimpMessagingTemplate`. It's injected into `MessageServiceImpl` exactly like a repository:

```java
@Service
@RequiredArgsConstructor
public class MessageServiceImpl implements MessageService {
    private final MessageRepository messageRepository;
    private final SimpMessagingTemplate messagingTemplate;
    ...

    public MessageResponseDTO sendMessage(SendMessageDTO dto, String senderEmail) {
        ...
        Message saved = messageRepository.save(message);
        MessageResponseDTO responseDTO = convertToDTO(saved);

        messagingTemplate.convertAndSend(
                "/topic/channels/" + responseDTO.getChannelId() + "/messages", responseDTO);

        return responseDTO;
    }
}
```

`convertAndSend(destination, payload)` serializes the payload and publishes it on the STOMP destination. Only clients authenticated on `CONNECT` and authorized to subscribe to `/topic/channels/{channelId}/messages` can receive the event.

The same response DTO is returned via HTTP and broadcast for message create/edit/reaction updates. Deletions use a `MESSAGE_DELETED` event containing the channel and message IDs because the message record has already been removed.

`sendMessage`, `editMessage`, `deleteMessage`, `addReaction`, and `removeReaction` all publish on the corresponding channel-scoped topic.

---

## 6. The `Message` Entity

```java
@Entity
@Table(name = "messages")
public class Message {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 5000)
    private String content;

    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "channel_id", nullable = false)
    private Channel channel;

    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @ManyToMany
    @JoinTable(name = "message_mentions",
            joinColumns = @JoinColumn(name = "message_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> mentions = new HashSet<>();

    @ElementCollection
    @CollectionTable(name = "message_reactions")
    @MapKeyColumn(name = "emoji")
    @Column(name = "reaction_count")
    private Map<String, Integer> reactions = new HashMap<>();

    private String relatedIssueKey;   // deliberately a loose String, not a FK — see below

    private Boolean edited = false;
    private LocalDateTime editedAt;

    @CreationTimestamp private LocalDateTime createdAt;
}
```

Interesting modeling choices:

- **`mentions` is a real `@ManyToMany`** (through an auto-managed `message_mentions` join table) — unlike `WorkspaceMember`/`ChannelMember`, this relationship carries **no extra data** (you're either mentioned or you're not, with no role/timestamp needed per-mention), so a plain `@ManyToMany` is the right tool here, in contrast to those other relationships which needed to be promoted to full entities (see `03-WORKSPACE-SERVICE.md` §3 for that contrast explained).
- **`reactions` is an aggregate `Map<String, Integer>`** retained for the existing REST response shape. Per-user ownership is stored separately in `message_user_reactions` through `MessageReaction`, with a database uniqueness constraint on `(message_id, user_id, emoji)`. This makes add/remove idempotent for each user while preserving reaction counts in `MessageResponseDTO`.
- **`relatedIssueKey` is a plain `String`, not a `@ManyToOne` to `Issue`** — this is called out explicitly in the overview (§6) as a deliberate decoupling: it lets a message reference an issue (e.g. `"Discussing COLL-42"`) for UI purposes (linkifying/searching) without creating a hard foreign-key dependency between the `message` and `issue` packages, and without any risk that deleting an `Issue` could ever cascade into breaking or deleting a `Message`.

---

## 7. `MessageServiceImpl` — Business Rules

### Sending a message

```java
Channel channel = channelRepository.findById(dto.getChannelId()).orElseThrow(...);
// caller must be able to view this channel — reuses the exact same
// public-channel-vs-private-channel-membership logic as ChannelServiceImpl.getChannelById()
```

Before a message can be sent, the service re-derives the same visibility rule documented in `04-CHANNEL-SERVICE.md` §4 (public channel → workspace membership suffices; private channel → explicit `ChannelMember` row required). This is intentional duplication rather than a call into `ChannelService` — each service is responsible for validating access to the entities *it* touches, keeping modules loosely coupled (the `message` module depends on `channel`/`workspace` *repositories* directly, but not on `ChannelService`'s Java interface — a deliberate boundary that avoids a tangled web of service-to-service calls across modules).

### Editing / Deleting — sender-only

```java
if (!message.getSender().getId().equals(user.getId()))
    throw new UserAccessDeniedException("You can only edit your own messages");
```

Unlike channels (creator OR workspace-owner OR admin), message edit/delete is **strictly sender-only** — there's no "channel owner can edit anyone's message" escalation path in this codebase. Editing sets `edited = true` and stamps `editedAt`, which the frontend can use to show an "(edited)" label, mirroring familiar chat-app UX.

### Reactions — one record per user and emoji

```java
Optional<MessageReaction> existing =
        messageReactionRepository.findByMessageIdAndUserIdAndEmoji(messageId, user.getId(), emoji);
if (existing.isEmpty()) {
    // Persist the user's reaction and increment the aggregate count.
}
```

Adding a reaction twice from the same user does not increment the count twice. Removing a reaction removes only that user's record; callers cannot decrement other users' reactions. Both operations require channel access, and message mutations also reject suspended workspaces. The response still exposes the aggregate emoji-to-count map.

---

## 8. `MessageController` — Endpoint Reference

| Method | Path | Purpose | Broadcasts To |
|---|---|---|---|
| `POST` | `/api/channels/{channelId}/messages` | Send a message | `/topic/channels/{channelId}/messages` |
| `PUT` | `/api/channels/{channelId}/messages/{id}` | Edit own message | `/topic/channels/{channelId}/messages` |
| `DELETE` | `/api/channels/{channelId}/messages/{id}` | Delete own message | `/topic/channels/{channelId}/messages` |
| `POST` | `/api/channels/{channelId}/messages/{id}/reactions/{emoji}` | Add own reaction | — |
| `DELETE` | `/api/channels/{channelId}/messages/{id}/reactions/{emoji}` | Remove own reaction | — |
| `GET` | `/api/channels/{channelId}/messages?page=0&size=20` | Paginated message history | — |
| `GET` | `/api/channels/{channelId}/messages/{id}` | Get a message in that channel | — |

---

## 9. Full Real-Time Send Workflow — Sequence Diagram

This shows both the sender's synchronous HTTP round trip *and* how a second, already-connected client receives the update live.

```mermaid
sequenceDiagram
    participant SenderClient as Sender's Browser
    participant OtherClient as Other Member's Browser (already connected)
    participant WS as WebSocket /ws/messaging endpoint
    participant MessageController
    participant MessageServiceImpl
    participant ChannelRepository
    participant MessageRepository
    participant SimpMessagingTemplate

    Note over OtherClient,WS: Earlier: OtherClient connected with JWT and subscribed to /topic/channels/5/messages

    SenderClient->>MessageController: POST /api/channels/5/messages {content:"hi"} Bearer <jwt>
    MessageController->>MessageServiceImpl: sendMessage(dto, senderEmail)
    MessageServiceImpl->>ChannelRepository: findById(5)
    MessageServiceImpl->>MessageServiceImpl: verify visibility (public→workspace member, private→channel member)
    MessageServiceImpl->>MessageRepository: save(new Message)
    MessageRepository-->>MessageServiceImpl: saved Message (id, createdAt)
    MessageServiceImpl->>MessageServiceImpl: convertToDTO(saved)
    MessageServiceImpl->>SimpMessagingTemplate: convertAndSend("/topic/channels/5/messages", responseDTO)
    SimpMessagingTemplate->>WS: publish JSON payload
    WS-->>OtherClient: pushes message instantly over open socket
    MessageServiceImpl-->>MessageController: MessageResponseDTO
    MessageController-->>SenderClient: 201 Created {responseDTO}
```

Notice the two arrows out of `MessageServiceImpl` at the end happen in the same method call, one right after the other: the WebSocket push (to *everyone else*) and the HTTP response (to the *sender*) are two independent effects of one successful business operation — neither depends on the other succeeding.

---

## 10. Reused Elsewhere: Board Real-Time Updates

The `issue` module uses the same broadcast pattern for live Kanban-board updates and publishes to `/topic/projects/{projectId}`. Subscriptions to this destination are also authorized against active workspace membership. See `07-ISSUE-SERVICE.md` and `08-SPRINT-AND-BOARD-SERVICE.md` for issue-board details.

---

## 11. FAQ / Things You Should Be Able to Answer

**Q: When I send a chat message, does it travel over the WebSocket?**
A: No. It's sent as an authenticated `POST /api/channels/{channelId}/messages` HTTP request. The WebSocket pushes the result to authorized subscribers after it's saved.

**Q: How does the server know which clients should receive a given message?**
A: The server publishes to `/topic/channels/{channelId}/messages`. Before accepting a subscription, `StompAuthenticationInterceptor` verifies active workspace membership and, for private channels, channel membership. Subscriptions to the legacy global messages topic are rejected.

**Q: Would this real-time setup work if I deployed two backend instances behind a load balancer?**
A: Not without changes — `enableSimpleBroker` is in-memory per instance. A message broadcast from an HTTP request landing on instance A won't reach a socket connected to instance B. Scaling this out would require switching to `enableStompBrokerRelay` pointed at an external broker (e.g. RabbitMQ with STOMP support).

**Q: Can I edit or delete someone else's message if I'm the channel creator?**
A: No — message edit/delete is strictly limited to the original sender in this codebase, with no creator/owner/admin override.

**Q: What happens if I add the same emoji reaction twice?**
A: The second add is idempotent. To remove a reaction, call the delete reaction endpoint; it removes only the authenticated user's reaction.

**Q: Does `relatedIssueKey` guarantee the referenced issue still exists?**
A: No — it's a plain string, not a validated foreign key. It's intentionally loose so the `message` module has zero hard dependency on the `issue` module; a stale or even a mistyped issue key is possible and simply wouldn't resolve to anything on the frontend.
