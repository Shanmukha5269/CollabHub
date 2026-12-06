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
