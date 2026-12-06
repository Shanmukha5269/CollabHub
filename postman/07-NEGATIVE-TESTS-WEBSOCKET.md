# 07 - Negative Tests and WebSocket

## Authorization negatives

- No bearer token: protected request should fail authentication.
- USER calls `/api/admin/**`: 403.
- Workspace MEMBER adds/removes workspace member: 403.
- Workspace MEMBER updates/deletes workspace: 403.
- Channel noncreator/nonowner updates/deletes/adds channel member: 403.
- Private-channel nonmember reads/sends/messages: 403.
- Nonowner/noncreator updates/deletes project: 403.
- Nonreporter/nonowner deletes issue: 403.
- One user edits/deletes another user's message: 403.
- Assignee outside workspace: 403.
- Workspace nonmember creates project/issue/channel/sprint: 403.

## Lifecycle negatives

- Duplicate workspace name for the owner: 400/409.
- Duplicate project key: 400.
- Duplicate project name in same workspace: 400.
- Deleting project with issues/sprints: 409.
- Invalid issue status/type/priority enum: 400.
- Start non-PLANNING sprint: 400.
- Start second sprint while active sprint exists: 400.
- Complete non-ACTIVE sprint: 400.
- Update completed sprint: 400.
- Invalid sprint end date: 400.

## Comments

No comment API is implemented. Do not send comments through issue endpoints; no comment entity or controller exists.

## STOMP WebSocket

Endpoint:

```text
ws://localhost:${PORT}/ws/messaging
```

CONNECT native header:

```text
Authorization: Bearer <accessToken>
```

Subscriptions:

```text
/topic/channels/{channelId}/messages
/topic/projects/{projectId}
```

The interceptor rejects unauthenticated connects, client `SEND`, and subscriptions outside these two destination shapes. Channel subscription requires workspace membership and private-channel membership. Project subscription requires workspace membership.

## Realtime events

Messages:
- Create, update, and delete events are published in channel topics.

Issues:
- Create, update, status, and delete events are published in project topics.

## No notification REST API

There is no notification entity or notification controller. Mentions are stored on messages and realtime events are delivered through STOMP.
