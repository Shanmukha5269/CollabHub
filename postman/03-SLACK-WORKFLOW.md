# 03 - Slack Workflow

## Create workspace

Login as Alice:

```http
POST /api/workspaces
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

```json
{
  "name": "Acme Delivery",
  "description": "Product and engineering collaboration"
}
```

Save `id` as `WORKSPACE_ID`. Alice becomes workspace OWNER.

## Add workspace members

```http
POST /api/workspaces/{WORKSPACE_ID}/members
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

```json
{
  "userId": 2,
  "role": "MEMBER"
}
```

Repeat for Carol using `CAROL_ID`.

Verify:

```http
GET /api/workspaces/{WORKSPACE_ID}/members
```

Negative test: Bob adds Carol while Bob is ordinary MEMBER; expect 403.

## Transfer workspace ownership

This endpoint is available only to the current workspace owner. It is not an ordinary owner-or-ADMIN bypass.

As Alice:

```http
PUT /api/workspaces/{WORKSPACE_ID}/transfer-ownership
Authorization: Bearer <ALICE_ACCESS_TOKEN>
Content-Type: application/json
```

```json
{
  "newOwnerUserId": 2
}
```

Expected:
- Bob becomes workspace `OWNER`.
- Alice becomes workspace `MEMBER`.
- Alice no longer has owner-only add/remove/transfer permissions.

Verify:

```http
GET /api/workspaces/{WORKSPACE_ID}/members
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

Negative tests:
- Bob's former self calls transfer ownership before Alice has transferred back: 403.
- Alice transfers ownership to herself: 400.
- Alice transfers ownership to an inactive user or a nonmember: 404/403/400 according to the service guard.

For the rest of this Slack example, continue using Alice or Bob according to the stated owner/creator rule.

## Create channels

Public channel as Bob:

```http
POST /api/channels
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

```json
{
  "name": "release-planning",
  "description": "Release coordination",
  "workspaceId": 1,
  "isPrivate": false
}
```

Save `id` as `PUBLIC_CHANNEL_ID`.

Private channel:

```json
{
  "name": "leadership",
  "description": "Leadership-only discussion",
  "workspaceId": 1,
  "isPrivate": true
}
```

Save `id` as `PRIVATE_CHANNEL_ID`.

## Channel membership

As channel creator or workspace owner:

```http
POST /api/channels/{PRIVATE_CHANNEL_ID}/members
```

```json
{ "userId": 3 }
```

Self/creator/owner can remove:

```http
DELETE /api/channels/{PRIVATE_CHANNEL_ID}/members
```

```json
{ "userId": 3 }
```

Verify:

```http
GET /api/channels/{PRIVATE_CHANNEL_ID}/members
```

## Send and retrieve messages

```http
POST /api/channels/{PUBLIC_CHANNEL_ID}/messages
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

```json
{
  "content": "Release candidate is ready for review.",
  "mentionedUserIds": [3],
  "relatedIssueKey": "ACME-1"
}
```

Save `id` as `MESSAGE_ID`. `relatedIssueKey` is only optional key-shaped text; it does not validate or create a Jira issue relation.

```http
GET /api/channels/{PUBLIC_CHANNEL_ID}/messages/{MESSAGE_ID}
GET /api/channels/{PUBLIC_CHANNEL_ID}/messages?page=0&size=20
```

## Edit, delete, and react

Bob edits his own message:

```http
PUT /api/channels/{PUBLIC_CHANNEL_ID}/messages/{MESSAGE_ID}
```

```json
{
  "content": "Release candidate is ready; Carol, please validate.",
  "mentionedUserIds": [3]
}
```

Bob deletes:

```http
DELETE /api/channels/{PUBLIC_CHANNEL_ID}/messages/{MESSAGE_ID}
```

Carol adding/removing a reaction:

```http
POST /api/channels/{PUBLIC_CHANNEL_ID}/messages/{MESSAGE_ID}/reactions/%F0%9F%91%8D
DELETE /api/channels/{PUBLIC_CHANNEL_ID}/messages/{MESSAGE_ID}/reactions/%F0%9F%91%8D
```
